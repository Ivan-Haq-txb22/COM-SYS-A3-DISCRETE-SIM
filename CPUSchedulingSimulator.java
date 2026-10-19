import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.PriorityQueue;

public class CPUSchedulingSimulator {

    private static final double RR_QUANTUM = 2.0;
    private static final double EPSILON = 1e-9;

    enum Policy {
        FCFS,
        SJF,
        SRTF,
        RR,
        HRRN
    }

    enum EventType {
        ARRIVAL,
        DEPARTURE,
        QUANTUM_EXPIRE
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

        Event(double time, EventType type, Process process,
              long sequence, int dispatchVersion) {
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
        private final List<Process> allProcesses = new ArrayList<>();

        private double clock = 0;
        private double cpuBusyTime = 0;
        private double readyQueueArea = 0;

        private long sequence = 0;

        private int arrivalEventsProcessed = 0;
        private int completedProcesses = 0;

        private Process runningProcess = null;

        Simulation(Process[] processes, Policy policy) {
            this.policy = policy;
            allProcesses.addAll(List.of(processes));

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

                if (elapsed < -EPSILON) {
                    throw new IllegalStateException(
                            "Event occurred before current clock."
                    );
                }

                if (elapsed < 0) {
                    elapsed = 0;
                }

                if (runningProcess != null) {
                    runningProcess.remainingServiceTime -= elapsed;
                    cpuBusyTime += elapsed;

                    if (runningProcess.remainingServiceTime < 0
                            && runningProcess.remainingServiceTime > -EPSILON) {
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

                    case QUANTUM_EXPIRE:
                        handleQuantumExpiration(event);
                        break;
                }
            }

            if (completedProcesses != allProcesses.size()) {
                throw new IllegalStateException(
                        "Simulation ended before all processes completed."
                );
            }
        }

        private void handleArrival(Process process) {
            arrivalEventsProcessed++;

            if (policy == Policy.SRTF && runningProcess != null
                    && process.remainingServiceTime
                    < runningProcess.remainingServiceTime) {

                Process preempted = runningProcess;
                runningProcess = null;

                readyQueue.add(preempted);
                readyQueue.add(process);

                dispatchIfIdle();
                return;
            }

            readyQueue.add(process);

            if (runningProcess == null) {
                dispatchIfIdle();
            }
        }

        private void handleDeparture(Event event) {
            if (!isCurrentEvent(event)) {
                return;
            }

            runningProcess.remainingServiceTime = 0;
            runningProcess.completionTime = clock;
            completedProcesses++;

            runningProcess = null;
            dispatchIfIdle();
        }

        private void handleQuantumExpiration(Event event) {
            if (!isCurrentEvent(event)) {
                return;
            }

            Process expired = runningProcess;
            runningProcess = null;

            readyQueue.add(expired);
            dispatchIfIdle();
        }

        private boolean isCurrentEvent(Event event) {
            return runningProcess != null
                    && event.process == runningProcess
                    && event.dispatchVersion
                    == runningProcess.dispatchVersion;
        }

        private double responseRatio(Process process) {
            double waitingTime = clock - process.arrivalTime;

            return (waitingTime + process.serviceTime)
                    / process.serviceTime;
        }

        private int selectNextProcessIndex() {
            if (policy == Policy.FCFS || policy == Policy.RR) {
                return 0;
            }

            int bestIndex = 0;

            for (int i = 1; i < readyQueue.size(); i++) {
                Process candidate = readyQueue.get(i);
                Process best = readyQueue.get(bestIndex);

                boolean candidateIsBetter = false;

                switch (policy) {
                    case SJF:
                        if (candidate.serviceTime < best.serviceTime) {
                            candidateIsBetter = true;
                        } else if (candidate.serviceTime == best.serviceTime
                                && candidate.id < best.id) {
                            candidateIsBetter = true;
                        }
                        break;

                    case SRTF:
                        if (candidate.remainingServiceTime
                                < best.remainingServiceTime) {
                            candidateIsBetter = true;
                        } else if (candidate.remainingServiceTime
                                == best.remainingServiceTime
                                && candidate.id < best.id) {
                            candidateIsBetter = true;
                        }
                        break;

                    case HRRN:
                        double candidateRatio = responseRatio(candidate);
                        double bestRatio = responseRatio(best);

                        if (candidateRatio > bestRatio + EPSILON) {
                            candidateIsBetter = true;
                        } else if (Math.abs(candidateRatio - bestRatio)
                                <= EPSILON && candidate.id < best.id) {
                            candidateIsBetter = true;
                        }
                        break;

                    default:
                        break;
                }

                if (candidateIsBetter) {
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

            if (runningProcess.startTime < 0) {
                runningProcess.startTime = clock;
            }

            runningProcess.dispatchVersion++;

            double runDuration = runningProcess.remainingServiceTime;
            EventType nextEventType = EventType.DEPARTURE;

            if (policy == Policy.RR
                    && runningProcess.remainingServiceTime > RR_QUANTUM) {
                runDuration = RR_QUANTUM;
                nextEventType = EventType.QUANTUM_EXPIRE;
            }

            events.add(new Event(
                    clock + runDuration,
                    nextEventType,
                    runningProcess,
                    sequence++,
                    runningProcess.dispatchVersion
            ));
        }

        void printSummary() {
            double totalTurnaround = 0;
            double totalWaiting = 0;
            double totalResponse = 0;

            for (Process process : allProcesses) {
                double turnaround =
                        process.completionTime - process.arrivalTime;

                double waiting = turnaround - process.serviceTime;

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
                    clock > 0 ? cpuBusyTime / clock * 100.0 : 0;

            double throughput =
                    clock > 0 ? count / (clock / 1000.0) : 0;

            double averageReadyQueueLength =
                    clock > 0 ? readyQueueArea / clock : 0;

            System.out.println();
            System.out.println("========================================");
            System.out.println("Scheduling Policy: " + policy);

            if (policy == Policy.RR) {
                System.out.printf(
                        "Time quantum:              %.1f ms%n",
                        RR_QUANTUM
                );
            }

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
    }

    static Process[] loadProcesses(Path path) throws IOException {
        List<String> lines = Files.readAllLines(path);
        List<Process> processes = new ArrayList<>();

        for (String line : lines) {
            line = line.trim();

            if (line.isEmpty()) {
                continue;
            }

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
            double arrivalTime =
                    Double.parseDouble(fields[1].trim());
            double serviceTime =
                    Double.parseDouble(fields[2].trim());

            if (arrivalTime < 0 || serviceTime <= 0) {
                throw new IllegalArgumentException(
                        "Arrival time must be nonnegative and service "
                                + "time must be positive: " + line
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

            System.out.println(
                    "Loaded workload: " + workload.length + " processes"
            );
            System.out.println(
                    "Input file: " + inputPath.toAbsolutePath()
            );

            for (Policy policy : Policy.values()) {
                Process[] simulationWorkload =
                        copyWorkload(workload);

                Simulation simulation =
                        new Simulation(simulationWorkload, policy);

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
