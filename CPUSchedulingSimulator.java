import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.PriorityQueue;

public class CPUSchedulingSimulator {

    enum Policy {
        FCFS,
        SJF,
        SRTF
    }

    enum EventType {
        ARRIVAL,
        DEPARTURE
    }

    static class Process {
        int id;
        double arrivalTime;
        double serviceTime;
        double remainingServiceTime;
        double startTime = -1;
        double completionTime = -1;
        int dispatchVersion = 0;

        Process(int id, double arrivalTime, double serviceTime) {
            this.id = id;
            this.arrivalTime = arrivalTime;
            this.serviceTime = serviceTime;
            this.remainingServiceTime = serviceTime;
        }

        Process copyForSimulation() {
            return new Process(id, arrivalTime, serviceTime);
        }
    }

    static class Event {
        double time;
        EventType type;
        Process process;
        long sequence;
        int dispatchVersion;

        Event(
                double time,
                EventType type,
                Process process,
                long sequence,
                int dispatchVersion) {
            this.time = time;
            this.type = type;
            this.process = process;
            this.sequence = sequence;
            this.dispatchVersion = dispatchVersion;
        }
    }

    static class Simulation {
        private final Policy policy;

        private final PriorityQueue<Event> events =
                new PriorityQueue<>(
                        Comparator.comparingDouble((Event e) -> e.time)
                                .thenComparingLong(e -> e.sequence)
                );

        private final List<Process> readyQueue = new ArrayList<>();

        private double clock = 0;
        private double cpuBusyTime = 0;
        private double readyQueueArea = 0;

        private long sequence = 0;

        private int arrivalEventsProcessed = 0;
        private int completedProcesses = 0;

        private Process runningProcess = null;

        Simulation(Process[] processes, Policy policy) {
            this.policy = policy;

            for (Process process : processes) {
                events.add(new Event(
                        process.arrivalTime,
                        EventType.ARRIVAL,
                        process,
                        sequence++,
                        0
                ));
            }
        }

        void run() {
            while (!events.isEmpty()) {
                Event event = events.poll();

                double elapsed = event.time - clock;

                if (elapsed < 0) {
                    throw new IllegalStateException(
                            "Event occurred before current clock."
                    );
                }

                // Account for CPU execution and ready-queue occupancy.
                if (runningProcess != null) {
                    runningProcess.remainingServiceTime -= elapsed;
                    cpuBusyTime += elapsed;

                    // Avoid tiny floating-point errors.
                    if (runningProcess.remainingServiceTime < 0
                            && runningProcess.remainingServiceTime > -1e-9) {
                        runningProcess.remainingServiceTime = 0;
                    }
                }

                readyQueueArea += readyQueue.size() * elapsed;
                clock = event.time;

                switch (event.type) {
                    case ARRIVAL:
                        handleArrival(event.process);
                        break;

                    case DEPARTURE:
                        handleDeparture(event);
                        break;
                }
            }
        }

        private void handleArrival(Process process) {
            arrivalEventsProcessed++;

            if (policy != Policy.SRTF || runningProcess == null) {
                readyQueue.add(process);

                if (runningProcess == null) {
                    dispatchIfIdle();
                }

                return;
            }

            // SRTF: compare the new process with the running process.
            if (process.remainingServiceTime
                    < runningProcess.remainingServiceTime) {

                Process preemptedProcess = runningProcess;
                runningProcess = null;

                // Save the interrupted process for later resumption.
                readyQueue.add(preemptedProcess);
                readyQueue.add(process);

                dispatchIfIdle();

            } else {
                // The running process remains on the CPU.
                readyQueue.add(process);
            }
        }

        private void handleDeparture(Event event) {
            // Ignore a departure from an earlier, invalid dispatch.
            if (runningProcess == null
                    || event.process != runningProcess
                    || event.dispatchVersion
                    != runningProcess.dispatchVersion) {
                return;
            }

            runningProcess.remainingServiceTime = 0;
            runningProcess.completionTime = clock;
            completedProcesses++;

            runningProcess = null;

            dispatchIfIdle();
        }

        private int selectNextProcessIndex() {
            // FCFS selects the process that entered the queue first.
            if (policy == Policy.FCFS) {
                return 0;
            }

            int bestIndex = 0;

            for (int i = 1; i < readyQueue.size(); i++) {
                Process candidate = readyQueue.get(i);
                Process best = readyQueue.get(bestIndex);

                double candidateTime;
                double bestTime;

                if (policy == Policy.SRTF) {
                    candidateTime = candidate.remainingServiceTime;
                    bestTime = best.remainingServiceTime;
                } else {
                    // SJF compares original service times.
                    candidateTime = candidate.serviceTime;
                    bestTime = best.serviceTime;
                }

                if (candidateTime < bestTime
                        || (candidateTime == bestTime
                        && candidate.id < best.id)) {
                    bestIndex = i;
                }
            }

            return bestIndex;
        }

        private void dispatchIfIdle() {
            if (runningProcess != null || readyQueue.isEmpty()) {
                return;
            }

            int index = selectNextProcessIndex();
            runningProcess = readyQueue.remove(index);

            // Response time uses the first time the process gets CPU access.
            if (runningProcess.startTime < 0) {
                runningProcess.startTime = clock;
            }

            // Every dispatch gets a new version.
            runningProcess.dispatchVersion++;

            double departureTime =
                    clock + runningProcess.remainingServiceTime;

            events.add(new Event(
                    departureTime,
                    EventType.DEPARTURE,
                    runningProcess,
                    sequence++,
                    runningProcess.dispatchVersion
            ));
        }

        void printSummary() {
            double totalTurnaround = 0;
            double totalWaiting = 0;
            double totalResponse = 0;

            for (Event event : events) {
                // Events are normally exhausted when run() finishes.
                // No metrics are collected from the remaining event queue.
            }

            // Completion and service metrics are gathered from the
            // process list retained by the simulation.
            for (Process process : allProcesses) {
                double turnaround =
                        process.completionTime - process.arrivalTime;

                double waiting =
                        turnaround - process.serviceTime;

                double response =
                        process.startTime - process.arrivalTime;

                totalTurnaround += turnaround;
                totalWaiting += waiting;
                totalResponse += response;
            }

            int count = allProcesses.size();

            double averageTurnaround = totalTurnaround / count;
            double averageWaiting = totalWaiting / count;
            double averageResponse = totalResponse / count;

            double cpuUtilization =
                    clock > 0 ? (cpuBusyTime / clock) * 100.0 : 0;

            double throughput =
                    clock > 0 ? count / (clock / 1000.0) : 0;

            double averageReadyQueueLength =
                    clock > 0 ? readyQueueArea / clock : 0;

            System.out.println();
            System.out.println("========================================");
            System.out.println("Scheduling Policy: " + policy);
            System.out.println("========================================");
            System.out.printf(
                    "Processes arrived:           %d%n",
                    arrivalEventsProcessed
            );
            System.out.printf(
                    "Processes completed:         %d%n",
                    completedProcesses
            );
            System.out.printf(
                    "Total completion time:       %.2f ms%n",
                    clock
            );
            System.out.printf(
                    "Total CPU busy time:         %.2f ms%n",
                    cpuBusyTime
            );
            System.out.printf(
                    "Average turnaround time:     %.2f ms%n",
                    averageTurnaround
            );
            System.out.printf(
                    "Average waiting time:        %.2f ms%n",
                    averageWaiting
            );
            System.out.printf(
                    "Average response time:       %.2f ms%n",
                    averageResponse
            );
            System.out.printf(
                    "CPU utilization:             %.2f%%%n",
                    cpuUtilization
            );
            System.out.printf(
                    "Throughput:                  %.4f processes/sec%n",
                    throughput
            );
            System.out.printf(
                    "Average ready queue length:  %.4f%n",
                    averageReadyQueueLength
            );
        }

        private final List<Process> allProcesses = new ArrayList<>();

        private void retainProcesses(Process[] processes) {
            allProcesses.clear();
            allProcesses.addAll(List.of(processes));
        }
    }

    static Process[] loadProcesses(Path path) throws IOException {
        List<String> lines = Files.readAllLines(path);
        List<Process> processes = new ArrayList<>();

        for (String line : lines) {
            line = line.trim();

            if (line.isEmpty()) {
                continue;
            }

            // Skip the column header.
            if (line.toLowerCase().contains("process_id")) {
                continue;
            }

            String[] fields = line.split("\\|");

            if (fields.length < 3) {
                throw new IllegalArgumentException(
                        "Invalid input line: " + line
                );
            }

            int id = Integer.parseInt(fields[0].trim());
            double arrivalTime = Double.parseDouble(fields[1].trim());
            double serviceTime = Double.parseDouble(fields[2].trim());

            if (arrivalTime < 0 || serviceTime <= 0) {
                throw new IllegalArgumentException(
                        "Arrival time must be nonnegative and "
                                + "service time must be positive: " + line
                );
            }

            processes.add(new Process(id, arrivalTime, serviceTime));
        }

        processes.sort(
                Comparator.comparingDouble((Process p) -> p.arrivalTime)
                        .thenComparingInt(p -> p.id)
        );

        return processes.toArray(new Process[0]);
    }

    static Process[] copyWorkload(Process[] original) {
        Process[] copy = new Process[original.length];

        for (int i = 0; i < original.length; i++) {
            copy[i] = original[i].copyForSimulation();
        }

        return copy;
    }

    public static void main(String[] args) {
        Path inputPath = args.length > 0
                ? Path.of(args[0])
                : Path.of("processes.dat");

        try {
            Process[] workload = loadProcesses(inputPath);

            if (workload.length == 0) {
                System.out.println("No processes found in input file.");
                return;
            }

            System.out.println("Loaded workload: " + workload.length
                    + " processes");
            System.out.println("Input file: " + inputPath.toAbsolutePath());

            for (Policy policy : Policy.values()) {
                Process[] simulationWorkload = copyWorkload(workload);

                Simulation simulation =
                        new Simulation(simulationWorkload, policy);

                // Retain the process objects so summary metrics can be read.
                simulation.retainProcesses(simulationWorkload);

                simulation.run();
                simulation.printSummary();
            }

        } catch (IOException e) {
            System.err.println(
                    "Could not read input file: " + e.getMessage()
            );
        } catch (RuntimeException e) {
            System.err.println(
                    "Simulation error: " + e.getMessage()
            );
        }
    }
}