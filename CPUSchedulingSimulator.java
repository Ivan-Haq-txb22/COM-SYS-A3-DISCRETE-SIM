import java.io.BufferedReader;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

public class CPUSchedulingSimulator {

    
    static class Process {
        final int id;
        final double arrivalTime;
        final double serviceTime;

    
        double remainingServiceTime;
        double startTime = -1.0;
        double completionTime = -1.0;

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

    
    static List<Process> loadProcesses(Path inputFile) throws IOException {
        List<Process> processes = new ArrayList<>();

        try (BufferedReader reader = Files.newBufferedReader(inputFile)) {
            String line;
            int lineNumber = 0;

            while ((line = reader.readLine()) != null) {
                lineNumber++;
                line = line.trim();

                if (line.isEmpty()) {
                    continue;
                }

                
                if (lineNumber == 1 && line.toLowerCase().contains("process_id")) {
                    continue;
                }

                String[] fields = line.split("\\|");
                if (fields.length != 3) {
                    throw new IOException(
                        "Invalid record on line " + lineNumber
                        + ": expected 3 pipe-separated fields, got " + fields.length
                    );
                }

                try {
                    int id = Integer.parseInt(fields[0].trim());
                    double arrival = Double.parseDouble(fields[1].trim());
                    double service = Double.parseDouble(fields[2].trim());

                    if (id < 1) {
                        throw new IllegalArgumentException("process ID must be >= 1");
                    }
                    if (arrival < 0.0) {
                        throw new IllegalArgumentException("arrival time must be >= 0");
                    }
                    if (service <= 0.0) {
                        throw new IllegalArgumentException("service time must be > 0");
                    }

                    processes.add(new Process(id, arrival, service));
                } catch (IllegalArgumentException e) {
                    throw new IOException(
                        "Invalid process data on line " + lineNumber + ": " + line,
                        e
                    );
                }
            }
        }

        if (processes.isEmpty()) {
            throw new IOException("No process records were found in " + inputFile);
        }

       
        processes.sort((a, b) -> {
            int byArrival = Double.compare(a.arrivalTime, b.arrivalTime);
            return byArrival != 0 ? byArrival : Integer.compare(a.id, b.id);
        });

        return processes;
    }

    
    static Process[] copyWorkload(List<Process> workload) {
        Process[] copy = new Process[workload.size()];
        for (int i = 0; i < workload.size(); i++) {
            copy[i] = workload.get(i).copyForSimulation();
        }
        return copy;
    }

    static void printWorkloadSummary(List<Process> processes, Path source) {
        double lastArrival = 0.0;
        double totalService = 0.0;

        for (Process process : processes) {
            lastArrival = Math.max(lastArrival, process.arrivalTime);
            totalService += process.serviceTime;
        }

        System.out.println("Assignment 3 - Step 1: Workload loaded");
        System.out.println("Input file: " + source.toAbsolutePath());
        System.out.println("Number of processes: " + processes.size());
        System.out.printf("First process ID: %d%n", processes.get(0).id);
        System.out.printf("Last arrival time: %.2f ms%n", lastArrival);
        System.out.printf("Total requested CPU service: %.2f ms%n", totalService);
        System.out.println();
        System.out.println("First five processes (ordered by arrival time):");
        System.out.printf("%-8s | %-16s | %-20s%n",
                          "ID", "Arrival time (ms)", "Service time (ms)");
        System.out.println("---------|------------------|---------------------");

        int count = Math.min(5, processes.size());
        for (int i = 0; i < count; i++) {
            Process p = processes.get(i);
            System.out.printf("%-8d | %-16.2f | %-20.2f%n",
                              p.id, p.arrivalTime, p.serviceTime);
        }
    }

    public static void main(String[] args) {
        Path inputFile = args.length > 0
            ? Path.of(args[0])
            : Path.of("processes.dat");

        try {
            List<Process> workload = loadProcesses(inputFile);
            printWorkloadSummary(workload, inputFile);

            
            System.out.println();
            System.out.println("Step 1 complete. Workload is ready for the event simulator.");
        } catch (IOException e) {
            System.err.println("Could not load the Assignment 1 workload: " + e.getMessage());
            System.err.println("Make sure processes.dat exists and contains records formatted as:");
            System.err.println("process_id | arrival_time | requested_service_time");
            System.exit(1);
        }
    }
}
