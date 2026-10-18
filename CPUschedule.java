
public class CPUschedule
{
    enum SchedulingAlgorithm
    {
        FCFS, SJF, RR, HHRN, SRTF
    }

    enum EventType
    {
        ARRIVAL, DEPARTURE, QUANTUM_EXPIRE
    }

    class Process
    {
        private int processID;
        private double arrivalTime;
        private double serviceTime;
        private double remainingServiceTime;
        private double startTime;
        private double finishTime;
        

    }

    class Event
    {
        private double eventTime;
        EventType eventType;
        Process process;
    }
}
