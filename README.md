# CS 3360 Assignment 3 — CPU Scheduling Simulator

## Overview

This Java program simulates five CPU scheduling policies using the workload stored in `processes.dat`:

- **FCFS** — First-Come, First-Served
- **SJF** — Shortest Job First (non-preemptive)
- **SRTF** — Shortest Remaining Time First (preemptive)
- **RR** — Round Robin, with a default time quantum of **2.0 ms**
- **HRRN** — Highest Response Ratio Next

The simulator uses a discrete-event approach. Instead of advancing the simulation clock one millisecond at a time, it jumps between scheduled events. After running all five policies, it prints individual policy summaries and a Markdown comparison table.


## Input File

By default, the program reads `processes.dat` from the current working directory. Each data row must contain at least three pipe-separated fields:

```text
process_id | arrival_time | service_time
```

An alternate input-file path can be supplied as the first command-line argument.

## How the Simulator Works

### 1. Load and Prepare the Workload

The program reads the input file and creates a `Process` object for every valid row. Each process stores its ID, arrival time, required service time, remaining service time, first start time, and completion time.

Before each policy is simulated, the workload is copied. This prevents changes made during one simulation from affecting the results of another policy.

### 2. Maintain the Event Queue

The simulator uses a priority queue ordered by event timestamp. A sequence number determines the order of events with equal timestamps.

Three event types are supported:

- **ARRIVAL:** A process becomes available for CPU service.
- **DEPARTURE:** A process finishes its CPU service.
- **QUANTUM_EXPIRE:** A Round Robin time slice expires.

At each event, the simulator calculates the elapsed time since the previous event. If a process was running, its remaining service time is reduced and CPU busy time is updated. The simulator also accumulates the ready-queue area over the elapsed interval to calculate the average ready-queue length.

### 3. Apply the Scheduling Policy

When a process arrives, it is placed in the ready queue. Under SRTF, an arriving process can preempt the running process if its remaining service time is shorter.

When the CPU becomes idle, the scheduler selects the next process according to the active policy.

| Policy | Selection behavior |
|---|---|
| FCFS | Selects the process at the front of the ready queue. |
| SJF | Selects the ready process with the shortest original service time. It is non-preemptive. |
| SRTF | Selects the process with the shortest remaining service time and supports preemption. |
| RR | Selects from the front of the ready queue and runs for up to 2.0 ms before yielding the CPU if the process has not finished. |
| HRRN | Selects the process with the highest response ratio: `(waiting time + service time) / service time`. |

For SJF, SRTF, and HRRN, ties are resolved in favor of the process with the lower process ID.

Each CPU dispatch schedules a future departure or quantum-expiration event. Dispatch version numbers allow the simulator to ignore stale events after a process has been preempted or rescheduled.

### 4. Calculate Performance Metrics

After all processes complete, the simulator calculates these metrics:

- **Total completion time:** The simulation clock when the final process completes.
- **Total CPU busy time:** The accumulated time during which a process is running.
- **Average turnaround time:** Average of `completion time - arrival time`.
- **Average waiting time:** Average of `turnaround time - service time`.
- **Average response time:** Average of `first start time - arrival time`.
- **CPU utilization:** `CPU busy time / total completion time × 100`.
- **Throughput:** Number of completed processes divided by elapsed time in seconds.
- **Average ready-queue length:** Time-weighted ready-queue area divided by total completion time.

The individual policy summaries display time values in milliseconds. The comparison table converts time-based metrics to seconds. CPU utilization is shown as a percentage, throughput as processes per second, and queue length as an average number of processes.

## Build and Run

Compile the program from the directory containing `CPUSchedulingSimulator.java`:

```bash
javac CPUSchedulingSimulator.java
```

Run using the default input file:

```bash
java CPUSchedulingSimulator
```

To specify another workload file:

```bash
java CPUSchedulingSimulator "C:\path\to\processes.dat"
```

The program prints:

1. An individual summary for each scheduling policy.
2. A Markdown-formatted comparison table for FCFS, SJF, SRTF, RR with a 2.0 ms quantum, and HRRN.

## Optional Round Robin Quantum Experiments

The program includes an optional flag to run additional Round Robin experiments with 0.5 ms and 10.0 ms quanta:

```bash
java CPUSchedulingSimulator processes.dat --quantum-tests
```

These additional runs report the same performance metrics for each quantum. They do not replace the required 2.0 ms Round Robin result in the main comparison table.

## Interpreting the Results


### 1. Comparing Scheduling Policies

- **FCFS:** Executes processes in arrival order. It is straightforward and avoids preemption, but a long process can make shorter processes wait behind it.
- **SJF:** Selects the ready process with the shortest service time. It can reduce average waiting and turnaround times, but longer processes may wait for shorter processes to finish arriving and running.
- **SRTF:** Selects the process with the shortest remaining service time and can preempt the current process when a shorter job arrives. This can improve average waiting and turnaround times, but requires more scheduling decisions.
- **RR:** Gives each ready process up to a fixed time quantum before moving it to the back of the ready queue if it still needs CPU time. This supports responsiveness and sharing, although frequent context switches can add overhead in a real system.
- **HRRN:** Selects a process using its response ratio, calculated as `(waiting time + service time) / service time`. This considers both job length and waiting time, helping balance short-job preference with fairness.


### 2. Preemption Costs Versus Waiting Time

Preemptive scheduling, such as SRTF and RR, can allow other processes to use the CPU before the currently running process finishes. SRTF may reduce average waiting and turnaround times by prioritizing jobs with less remaining work. RR allows processes to receive CPU time repeatedly rather than waiting for one process to complete its entire service time.


### 3. Starvation and Fairness

Starvation occurs when a process waits indefinitely because other processes repeatedly receive scheduling priority.

- **FCFS** generally avoids starvation because processes are served in arrival order unless longer processes come before the shorter processes.
- **RR** promotes fairness by giving ready processes recurring opportunities to use the CPU, assuming the scheduler continues to operate.
- **SJF** can starve long processes if shorter jobs continue to arrive and receive priority.
- **SRTF** can also starve long processes when newly arriving jobs repeatedly have less remaining service time.
- **HRRN** helps reduce starvation by increasing a process's response ratio as its waiting time grows. This gives processes that have waited longer a better chance of being selected.


### 4. Effect of the Round Robin Time Quantum

The Round Robin time quantum determines the maximum time a process can use the CPU during one turn before it is moved to the back of the ready queue.

- **A smaller quantum (0.5 ms):** Processes receive CPU time more frequently, which can improve responsiveness. However, the scheduler performs more frequent quantum expirations and would generally incur more context-switch overhead in a real system.
- **The default quantum (2.0 ms):** Provides a middle ground between responsiveness and the number of scheduling decisions.
- **A larger quantum (10.0 ms):** Reduces the frequency of quantum expirations. However, processes may wait longer for their next turn, and RR begins to behave more like FCFS when the quantum is large relative to process service times.


## Error Handling

The program reports an error if it cannot read the input file, encounters a malformed data row, receives invalid arrival or service times, or ends the simulation before every process has completed.

If no processes are found, the program prints a message and exits.

## Project Files

- `CPUSchedulingSimulator.java` — Java implementation of the scheduling simulator.
- `processes.dat` — Workload input file supplied for the assignment.
- `README.md` — Program overview, implementation details, and execution instructions.