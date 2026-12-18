import java.util.*;

public class OsSchedulerSimulation {

    static class Process {
        final String pid;
        final int arrivalTime;
        final int burstTime;
        int remainingTime;
        int completionTime;
        int waitingTime;
        int turnaroundTime;

        Process(String pid, int arrivalTime, int burstTime) {
            this.pid = pid;
            this.arrivalTime = arrivalTime;
            this.burstTime = burstTime;
            this.remainingTime = burstTime;
        }

        Process copy() {
            return new Process(pid, arrivalTime, burstTime);
        }
    }

    static class Slice {
        final String pid;
        final int start;
        final int end;

        Slice(String pid, int start, int end) {
            this.pid = pid;
            this.start = start;
            this.end = end;
        }
    }

    static class SimResult {
        final String algorithm;
        final List<Slice> gantt;
        final List<Process> processes;
        final double avgWaiting;
        final double avgTurnaround;

        SimResult(String algorithm, List<Slice> gantt, List<Process> processes) {
            this.algorithm = algorithm;
            this.gantt = gantt;
            this.processes = processes;
            double wSum = 0, tSum = 0;
            for (Process p : processes) {
                p.turnaroundTime = p.completionTime - p.arrivalTime;
                p.waitingTime = p.turnaroundTime - p.burstTime;
                wSum += p.waitingTime;
                tSum += p.turnaroundTime;
            }
            this.avgWaiting = wSum / processes.size();
            this.avgTurnaround = tSum / processes.size();
        }
    }

    public static void main(String[] args) {
        List<Process> workload = List.of(
            new Process("P1", 0, 7),
            new Process("P2", 2, 4),
            new Process("P3", 4, 1),
            new Process("P4", 5, 4)
        );

        List<SimResult> results = List.of(
            simulateFcfs(cloneList(workload)),
            simulateSjfNonPreemptive(cloneList(workload)),
            simulateSrtf(cloneList(workload)),
            simulateRoundRobin(cloneList(workload), 2)
        );

        for (SimResult r : results) {
            printResult(r);
        }
        printComparison(results);
    }

    private static List<Process> cloneList(List<Process> src) {
        List<Process> out = new ArrayList<>(src.size());
        for (Process p : src) out.add(p.copy());
        return out;
    }

    private static SimResult simulateFcfs(List<Process> procs) {
        procs.sort(Comparator.comparingInt((Process p) -> p.arrivalTime).thenComparing(p -> p.pid));
        List<Slice> gantt = new ArrayList<>();
        int time = 0;
        for (Process p : procs) {
            if (time < p.arrivalTime) {
                gantt.add(new Slice("IDLE", time, p.arrivalTime));
                time = p.arrivalTime;
            }
            int start = time;
            time += p.burstTime;
            p.completionTime = time;
            gantt.add(new Slice(p.pid, start, time));
        }
        return new SimResult("FCFS", gantt, procs);
    }

    private static SimResult simulateSjfNonPreemptive(List<Process> procs) {
        List<Process> remaining = new ArrayList<>(procs);
        List<Process> done = new ArrayList<>();
        List<Slice> gantt = new ArrayList<>();
        int time = 0;

        while (!remaining.isEmpty()) {
            Process chosen = null;
            for (Process p : remaining) {
                if (p.arrivalTime <= time) {
                    if (chosen == null
                        || p.burstTime < chosen.burstTime
                        || (p.burstTime == chosen.burstTime && p.arrivalTime < chosen.arrivalTime)) {
                        chosen = p;
                    }
                }
            }
            if (chosen == null) {
                int nextArrival = remaining.stream().mapToInt(p -> p.arrivalTime).min().orElse(time);
                gantt.add(new Slice("IDLE", time, nextArrival));
                time = nextArrival;
                continue;
            }
            int start = time;
            time += chosen.burstTime;
            chosen.completionTime = time;
            gantt.add(new Slice(chosen.pid, start, time));
            remaining.remove(chosen);
            done.add(chosen);
        }
        done.sort(Comparator.comparing(p -> p.pid));
        return new SimResult("SJF (Non-Preemptive)", gantt, done);
    }

    private static SimResult simulateSrtf(List<Process> procs) {
        int n = procs.size();
        int completed = 0;
        int time = 0;
        List<Slice> gantt = new ArrayList<>();
        String currentPid = null;
        int sliceStart = 0;

        while (completed < n) {
            Process shortest = null;
            for (Process p : procs) {
                if (p.arrivalTime <= time && p.remainingTime > 0) {
                    if (shortest == null
                        || p.remainingTime < shortest.remainingTime
                        || (p.remainingTime == shortest.remainingTime && p.arrivalTime < shortest.arrivalTime)) {
                        shortest = p;
                    }
                }
            }
            String pid = (shortest == null) ? "IDLE" : shortest.pid;
            if (!pid.equals(currentPid)) {
                if (currentPid != null) {
                    gantt.add(new Slice(currentPid, sliceStart, time));
                }
                currentPid = pid;
                sliceStart = time;
            }
            time++;
            if (shortest != null) {
                shortest.remainingTime--;
                if (shortest.remainingTime == 0) {
                    shortest.completionTime = time;
                    completed++;
                }
            }
        }
        if (currentPid != null) {
            gantt.add(new Slice(currentPid, sliceStart, time));
        }
        return new SimResult("SRTF (Preemptive SJF)", gantt, procs);
    }

    private static SimResult simulateRoundRobin(List<Process> procs, int quantum) {
        List<Process> sorted = new ArrayList<>(procs);
        sorted.sort(Comparator.comparingInt((Process p) -> p.arrivalTime).thenComparing(p -> p.pid));
        Queue<Process> ready = new ArrayDeque<>();
        List<Slice> gantt = new ArrayList<>();

        int idx = 0;
        int time = 0;
        int completed = 0;

        while (completed < sorted.size()) {
            while (idx < sorted.size() && sorted.get(idx).arrivalTime <= time) {
                ready.add(sorted.get(idx++));
            }
            if (ready.isEmpty()) {
                int nextArrival = sorted.get(idx).arrivalTime;
                gantt.add(new Slice("IDLE", time, nextArrival));
                time = nextArrival;
                continue;
            }
            Process p = ready.poll();
            int exec = Math.min(quantum, p.remainingTime);
            int start = time;
            time += exec;
            p.remainingTime -= exec;
            gantt.add(new Slice(p.pid, start, time));

            while (idx < sorted.size() && sorted.get(idx).arrivalTime <= time) {
                ready.add(sorted.get(idx++));
            }
            if (p.remainingTime > 0) {
                ready.add(p);
            } else {
                p.completionTime = time;
                completed++;
            }
        }
        procs.sort(Comparator.comparing(p -> p.pid));
        return new SimResult("Round Robin (q=" + quantum + ")", gantt, procs);
    }

    private static void printResult(SimResult r) {
        System.out.println("=== " + r.algorithm + " ===");
        StringBuilder chart = new StringBuilder("Gantt: ");
        for (Slice s : r.gantt) {
            chart.append("[").append(s.start).append("-").append(s.pid).append("-").append(s.end).append("] ");
        }
        System.out.println(chart);
        System.out.printf("PID  Varis  Burst  Bitis  Bekleme  Donus%n");
        for (Process p : r.processes) {
            System.out.printf("%-4s %5d %6d %6d %7d %6d%n",
                p.pid, p.arrivalTime, p.burstTime, p.completionTime, p.waitingTime, p.turnaroundTime);
        }
        System.out.printf("Ort. Bekleme: %.2f | Ort. Donus: %.2f%n%n", r.avgWaiting, r.avgTurnaround);
    }

    private static void printComparison(List<SimResult> results) {
        System.out.println("=== OZET KARSILASTIRMA ===");
        System.out.printf("%-26s %12s %12s%n", "Algoritma", "Ort. Bekleme", "Ort. Donus");
        for (SimResult r : results) {
            System.out.printf("%-26s %12.2f %12.2f%n", r.algorithm, r.avgWaiting, r.avgTurnaround);
        }
    }
}
