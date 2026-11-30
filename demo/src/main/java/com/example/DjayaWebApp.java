package com.example;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import org.cloudsimplus.brokers.DatacenterBroker;
import org.cloudsimplus.brokers.DatacenterBrokerSimple;
import org.cloudsimplus.cloudlets.Cloudlet;
import org.cloudsimplus.cloudlets.CloudletSimple;
import org.cloudsimplus.core.CloudSimPlus;
import org.cloudsimplus.datacenters.DatacenterSimple;
import org.cloudsimplus.hosts.Host;
import org.cloudsimplus.hosts.HostSimple;
import org.cloudsimplus.resources.Pe;
import org.cloudsimplus.resources.PeSimple;
import org.cloudsimplus.schedulers.cloudlet.CloudletSchedulerSpaceShared;
import org.cloudsimplus.schedulers.vm.VmSchedulerSpaceShared;
import org.cloudsimplus.vms.Vm;
import org.cloudsimplus.vms.VmSimple;

/**
 * Embedded HTTP Web Server untuk visualisasi interaktif dan eksekusi langsung
 * simulasi CloudSim Plus:
 * - Discrete JAYA (DJAYA) & DJAYA + 2-opt
 * - Simulated Annealing (SA) & SA + OPT-2
 * (SOKA C Kelompok 4).
 */
public class DjayaWebApp {

    private static final double[] VM_TYPE_MIPS = {500, 800, 1000, 1300, 1600};
    private static final int[] VM_TYPE_PES = {1, 1, 2, 2, 3};
    private static final int HOST_COUNT = 20;
    private static final int HOST_PES = 6;

    public static void main(String[] args) throws IOException {
        int port = 8080;
        if (args.length > 0) {
            try {
                port = Integer.parseInt(args[0]);
            } catch (NumberFormatException ignored) {
            }
        }
        HttpServer server = startServer(port);
        System.out.println("======================================================================");
        System.out.println("  SOKA C Kelompok 4 — CloudSim Plus (SA + OPT-2 & DJAYA + 2-opt) Web");
        System.out.printf("  Server berjalan di: http://localhost:%d%n", server.getAddress().getPort());
        System.out.println("  Tekan Ctrl+C untuk menghentikan server.");
        System.out.println("======================================================================");
    }

    public static HttpServer startServer(int port) throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress(port), 0);
        server.createContext("/", DjayaWebApp::handleIndex);
        server.createContext("/api/health", DjayaWebApp::handleHealth);
        server.createContext("/api/simulate", DjayaWebApp::handleSimulate);
        server.createContext("/api/compare", DjayaWebApp::handleCompare);
        server.start();
        return server;
    }

    private static void handleIndex(HttpExchange exchange) throws IOException {
        String path = exchange.getRequestURI().getPath();
        if (!"/".equals(path) && !"/index.html".equals(path)) {
            sendText(exchange, 404, "text/plain; charset=utf-8", "404 Not Found");
            return;
        }

        byte[] content = loadDashboardHtml();
        exchange.getResponseHeaders().set("Content-Type", "text/html; charset=utf-8");
        exchange.sendResponseHeaders(200, content.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(content);
        }
    }

    private static byte[] loadDashboardHtml() throws IOException {
        try (InputStream in = DjayaWebApp.class.getResourceAsStream("/web/index.html")) {
            if (in != null) {
                return in.readAllBytes();
            }
        }
        Path[] candidates = {
            Path.of("src/main/resources/web/index.html"),
            Path.of("demo/src/main/resources/web/index.html"),
            Path.of("../web/index.html"),
            Path.of("web/index.html")
        };
        for (Path candidate : candidates) {
            if (Files.exists(candidate)) {
                return Files.readAllBytes(candidate);
            }
        }
        throw new IOException("Dashboard HTML file not found.");
    }

    private static void handleHealth(HttpExchange exchange) throws IOException {
        addCors(exchange);
        String json = "{\"status\":\"ok\",\"engine\":\"CloudSim Plus 8.0.0 (Java Live Engine)\",\"group\":\"SOKA C Kelompok 4\"}";
        sendText(exchange, 200, "application/json; charset=utf-8", json);
    }

    private static void handleSimulate(HttpExchange exchange) throws IOException {
        addCors(exchange);
        try {
            Map<String, String> params = parseQuery(exchange.getRequestURI());
            Scenario scenario = parseScenario(params.getOrDefault("scenario", "GOCJ_500_TASKS_50_VMS"));
            String algorithm = params.getOrDefault("algorithm", "DJAYA_OPT2").toUpperCase(Locale.ROOT);
            int seed = parseInt(params.get("seed"), 1, 1, 100);
            int n = parseInt(params.get("n"), DiscreteJaya.DEFAULT_POPULATION_SIZE, 4, 200);
            int maxFes = parseInt(params.get("maxFes"), DiscreteJaya.DEFAULT_MAX_EVALUATIONS, 100, 200_000);
            double st1 = parseDouble(params.get("st1"), DiscreteJaya.DEFAULT_ST1, 0.0, 1.0);
            double st2 = parseDouble(params.get("st2"), DiscreteJaya.DEFAULT_ST2, 0.0, 1.0);
            DiscreteJaya.TransformationMode mode = parseMode(params.getOrDefault("mode", "COMBINED_2"));

            double initialTemp = parseDouble(params.get("initialTemp"), 100.0, 1.0, 10_000.0);
            double minTemp = parseDouble(params.get("minTemp"), 0.001, 0.00001, 10.0);
            double coolingRate = parseDouble(params.get("coolingRate"), 0.95, 0.50, 0.999);
            int iterPerTemp = parseInt(params.get("iterPerTemp"), 100, 1, 2000);

            SimulationReport report = executeSimulation(
                    scenario, algorithm, seed, n, maxFes, st1, st2, mode,
                    initialTemp, minTemp, coolingRate, iterPerTemp);
            sendText(exchange, 200, "application/json; charset=utf-8", report.toJson(true));
        } catch (Exception e) {
            String err = String.format(Locale.US, "{\"error\":\"%s\"}", escapeJson(e.getMessage()));
            sendText(exchange, 400, "application/json; charset=utf-8", err);
        }
    }

    private static void handleCompare(HttpExchange exchange) throws IOException {
        addCors(exchange);
        try {
            Map<String, String> params = parseQuery(exchange.getRequestURI());
            Scenario scenario = parseScenario(params.getOrDefault("scenario", "GOCJ_500_TASKS_50_VMS"));
            int seed = parseInt(params.get("seed"), 1, 1, 100);
            int n = parseInt(params.get("n"), DiscreteJaya.DEFAULT_POPULATION_SIZE, 4, 200);
            int maxFes = parseInt(params.get("maxFes"), DiscreteJaya.DEFAULT_MAX_EVALUATIONS, 100, 200_000);
            double st1 = parseDouble(params.get("st1"), DiscreteJaya.DEFAULT_ST1, 0.0, 1.0);
            double st2 = parseDouble(params.get("st2"), DiscreteJaya.DEFAULT_ST2, 0.0, 1.0);
            DiscreteJaya.TransformationMode mode = parseMode(params.getOrDefault("mode", "COMBINED_2"));

            double initialTemp = parseDouble(params.get("initialTemp"), 100.0, 1.0, 10_000.0);
            double minTemp = parseDouble(params.get("minTemp"), 0.001, 0.00001, 10.0);
            double coolingRate = parseDouble(params.get("coolingRate"), 0.95, 0.50, 0.999);
            int iterPerTemp = parseInt(params.get("iterPerTemp"), 100, 1, 2000);

            String[] algorithms = {"BASELINE", "DISCRETE_JAYA", "DJAYA_OPT2", "SIMULATED_ANNEALING", "SA_OPT2"};
            StringBuilder sb = new StringBuilder();
            sb.append("{\"scenario\":\"").append(escapeJson(scenario.label())).append("\",");
            sb.append("\"seed\":").append(seed).append(",\"results\":[");
            for (int i = 0; i < algorithms.length; i++) {
                if (i > 0) {
                    sb.append(",");
                }
                SimulationReport report = executeSimulation(
                        scenario, algorithms[i], seed, n, maxFes, st1, st2, mode,
                        initialTemp, minTemp, coolingRate, iterPerTemp);
                sb.append(report.toJson(false));
            }
            sb.append("]}");
            sendText(exchange, 200, "application/json; charset=utf-8", sb.toString());
        } catch (Exception e) {
            String err = String.format(Locale.US, "{\"error\":\"%s\"}", escapeJson(e.getMessage()));
            sendText(exchange, 400, "application/json; charset=utf-8", err);
        }
    }

    static SimulationReport executeSimulation(
            Scenario scenario,
            String algorithmKey,
            int seed,
            int populationSize,
            int maxFes,
            double st1,
            double st2,
            DiscreteJaya.TransformationMode mode) throws IOException {
        return executeSimulation(
                scenario, algorithmKey, seed, populationSize, maxFes, st1, st2, mode,
                100.0, 0.001, 0.95, 100);
    }

    static SimulationReport executeSimulation(
            Scenario scenario,
            String algorithmKey,
            int seed,
            int populationSize,
            int maxFes,
            double st1,
            double st2,
            DiscreteJaya.TransformationMode mode,
            double initialTemp,
            double minTemp,
            double coolingRate,
            int iterPerTemp) throws IOException {

        long startTimeNs = System.nanoTime();
        long[] taskLengths = new WorkloadLoader().load(scenario);
        int vmCount = scenario.vmCount();

        double[] lengths = new double[taskLengths.length];
        for (int i = 0; i < taskLengths.length; i++) {
            lengths[i] = taskLengths[i];
        }
        double[] vmMips = new double[vmCount];
        int[] vmPes = new int[vmCount];
        for (int i = 0; i < vmCount; i++) {
            int type = i % VM_TYPE_MIPS.length;
            vmMips[i] = VM_TYPE_MIPS[type];
            vmPes[i] = VM_TYPE_PES[type];
        }

        int[] mapping = new int[taskLengths.length];
        double estimatedMakespan = 0.0;
        double preOpt2Makespan = 0.0;
        int opt2Swaps = 0;
        double[] operatorRates = {0.0, 0.0, 0.0};
        int[] operatorSelections = {0, 0, 0};
        int[] operatorSuccesses = {0, 0, 0};
        double[] convergence = new double[0];
        String algorithmLabel;

        switch (algorithmKey) {
            case "BASELINE" -> {
                algorithmLabel = "Baseline (Round Robin Broker)";
                for (int i = 0; i < mapping.length; i++) {
                    mapping[i] = i % vmCount;
                }
                DiscreteJaya evaluator = new DiscreteJaya(lengths, vmMips, vmPes, seed);
                estimatedMakespan = evaluator.fitness(mapping);
                preOpt2Makespan = estimatedMakespan;
                convergence = new double[] {estimatedMakespan};
            }
            case "DISCRETE_JAYA" -> {
                algorithmLabel = "Discrete JAYA (DJAYA)";
                DiscreteJaya djaya = new DiscreteJaya(lengths, vmMips, vmPes, populationSize, maxFes, st1, st2, mode, seed);
                mapping = djaya.solve();
                estimatedMakespan = djaya.fitness(mapping);
                preOpt2Makespan = estimatedMakespan;
                operatorRates = djaya.operatorSelectionPercentages();
                operatorSelections = djaya.operatorSelections();
                operatorSuccesses = djaya.operatorSuccesses();
                convergence = djaya.convergenceHistory();
            }
            case "DJAYA_OPT2" -> {
                algorithmLabel = "Discrete JAYA + 2-opt (DJAYA + OPT-2)";
                DiscreteJaya djaya = new DiscreteJaya(lengths, vmMips, vmPes, populationSize, maxFes, st1, st2, mode, seed);
                HybridDiscreteJayaOpt2 hybrid = new HybridDiscreteJayaOpt2(djaya);
                mapping = hybrid.solve();
                preOpt2Makespan = hybrid.preOpt2Fitness();
                estimatedMakespan = hybrid.postOpt2Fitness();
                opt2Swaps = hybrid.opt2SwapCount();
                operatorRates = djaya.operatorSelectionPercentages();
                operatorSelections = djaya.operatorSelections();
                operatorSuccesses = djaya.operatorSuccesses();
                convergence = djaya.convergenceHistory();
            }
            case "SIMULATED_ANNEALING" -> {
                algorithmLabel = "Simulated Annealing (SA)";
                SimulatedAnnealing sa = new SimulatedAnnealing(
                        lengths, vmMips, vmPes, initialTemp, minTemp, coolingRate, iterPerTemp, seed);
                mapping = sa.solve();
                estimatedMakespan = sa.fitness(mapping);
                preOpt2Makespan = estimatedMakespan;

                SaTelemetry telemetry = collectSaTelemetry(
                        lengths, vmMips, vmPes, initialTemp, minTemp, coolingRate, iterPerTemp, seed);
                convergence = telemetry.convergence;
                operatorSelections = telemetry.counts;
                operatorRates = telemetry.percentages;
            }
            case "SA_OPT2" -> {
                algorithmLabel = "Simulated Annealing + OPT-2";
                SimulatedAnnealing saForPre = new SimulatedAnnealing(
                        lengths, vmMips, vmPes, initialTemp, minTemp, coolingRate, iterPerTemp, seed);
                int[] saSol = saForPre.solve();
                preOpt2Makespan = saForPre.fitness(saSol);

                SimulatedAnnealing sa = new SimulatedAnnealing(
                        lengths, vmMips, vmPes, initialTemp, minTemp, coolingRate, iterPerTemp, seed);
                HybridSimulatedAnnealingOpt2 hybridSa = new HybridSimulatedAnnealingOpt2(sa);
                mapping = hybridSa.solve();
                estimatedMakespan = sa.fitness(mapping);
                opt2Swaps = countArrayDifferences(saSol, mapping) / 2;

                SaTelemetry telemetry = collectSaTelemetry(
                        lengths, vmMips, vmPes, initialTemp, minTemp, coolingRate, iterPerTemp, seed);
                convergence = telemetry.convergence;
                operatorSelections = telemetry.counts;
                operatorRates = telemetry.percentages;
            }
            default -> throw new IllegalArgumentException("Unknown algorithm: " + algorithmKey);
        }

        CloudSimPlus simulation = new CloudSimPlus();
        List<Host> hosts = createHosts();
        new DatacenterSimple(simulation, hosts);

        DatacenterBroker broker = new DatacenterBrokerSimple(simulation);
        List<Vm> vmList = createVms(vmCount);
        List<Cloudlet> cloudletList = createCloudlets(taskLengths);

        if (!"BASELINE".equals(algorithmKey)) {
            for (int i = 0; i < cloudletList.size(); i++) {
                cloudletList.get(i).setVm(vmList.get(mapping[i]));
            }
        }

        broker.submitVmList(vmList);
        broker.submitCloudletList(cloudletList);
        simulation.start();

        long elapsedMs = Math.max(1L, (System.nanoTime() - startTimeNs) / 1_000_000L);
        List<Cloudlet> finished = new ArrayList<>(broker.getCloudletFinishedList());
        finished.sort(Comparator.comparingLong(Cloudlet::getId));

        double actualMakespan = finished.stream()
                .mapToDouble(Cloudlet::getFinishTime)
                .max()
                .orElse(0.0);

        double[] vmTotalMi = new double[vmCount];
        double[] vmMaxMi = new double[vmCount];
        int[] vmTaskCount = new int[vmCount];
        double[] vmActualFinish = new double[vmCount];

        for (Cloudlet c : finished) {
            int v = (int) c.getVm().getId();
            if (v >= 0 && v < vmCount) {
                vmTotalMi[v] += c.getLength();
                vmMaxMi[v] = Math.max(vmMaxMi[v], c.getLength());
                vmTaskCount[v]++;
                vmActualFinish[v] = Math.max(vmActualFinish[v], c.getFinishTime());
            }
        }

        double maxVmTime = 0.0;
        double minVmTime = Double.POSITIVE_INFINITY;
        double sumVmTime = 0.0;
        for (int v = 0; v < vmCount; v++) {
            double t = vmActualFinish[v];
            maxVmTime = Math.max(maxVmTime, t);
            minVmTime = Math.min(minVmTime, t);
            sumVmTime += t;
        }
        double avgVmTime = vmCount > 0 ? sumVmTime / vmCount : 1.0;
        double imbalanceDegree = avgVmTime > 0 ? (maxVmTime - minVmTime) / avgVmTime : 0.0;

        return new SimulationReport(
                scenario.name(),
                scenario.label(),
                algorithmKey,
                algorithmLabel,
                seed,
                taskLengths.length,
                vmCount,
                finished.size(),
                actualMakespan,
                estimatedMakespan,
                preOpt2Makespan,
                opt2Swaps,
                imbalanceDegree,
                elapsedMs,
                operatorRates,
                operatorSelections,
                operatorSuccesses,
                convergence,
                vmMips,
                vmPes,
                vmTaskCount,
                vmTotalMi,
                vmMaxMi,
                vmActualFinish,
                finished);
    }

    /**
     * Mengumpulkan kurva konvergensi suhu SA dan statistik penerimaan Metropolis
     * (Improving Moves, Probabilistic Boltzmann Accepts, Rejected Moves)
     * tanpa mengubah kelas SimulatedAnnealing asli.
     */
    private static SaTelemetry collectSaTelemetry(
            double[] cloudletLength,
            double[] vmMips,
            int[] vmPes,
            double initialTemp,
            double minTemp,
            double coolingRate,
            int iterPerTemp,
            long seed) {
        SimulatedAnnealing evaluator = new SimulatedAnnealing(
                cloudletLength, vmMips, vmPes, initialTemp, minTemp, coolingRate, iterPerTemp, seed);
        Random rng = new Random(seed);
        int[] current = new int[cloudletLength.length];
        for (int i = 0; i < current.length; i++) {
            current[i] = rng.nextInt(vmMips.length);
        }
        double currentCost = evaluator.fitness(current);
        double bestCost = currentCost;

        int improvingMoves = 0;
        int probabilisticAccepts = 0;
        int rejectedMoves = 0;
        List<Double> history = new ArrayList<>();
        history.add(bestCost);

        double temp = initialTemp;
        while (temp > minTemp) {
            for (int i = 0; i < iterPerTemp; i++) {
                int[] candidate = current.clone();
                int cloudletIdx = rng.nextInt(candidate.length);
                candidate[cloudletIdx] = rng.nextInt(vmMips.length);
                double candidateCost = evaluator.fitness(candidate);
                double delta = candidateCost - currentCost;

                if (delta < 0) {
                    improvingMoves++;
                    current = candidate;
                    currentCost = candidateCost;
                    if (currentCost < bestCost) {
                        bestCost = currentCost;
                    }
                } else if (Math.exp(-delta / temp) > rng.nextDouble()) {
                    probabilisticAccepts++;
                    current = candidate;
                    currentCost = candidateCost;
                } else {
                    rejectedMoves++;
                }
            }
            history.add(bestCost);
            temp *= coolingRate;
        }

        int sampleCount = Math.min(50, history.size());
        double[] sampled = new double[sampleCount];
        for (int i = 0; i < sampleCount; i++) {
            int idx = (int) Math.round((double) i * (history.size() - 1) / Math.max(1, sampleCount - 1));
            sampled[i] = history.get(idx);
        }

        int total = Math.max(1, improvingMoves + probabilisticAccepts + rejectedMoves);
        int[] counts = {improvingMoves, probabilisticAccepts, rejectedMoves};
        double[] percentages = {
            (improvingMoves * 100.0) / total,
            (probabilisticAccepts * 100.0) / total,
            (rejectedMoves * 100.0) / total
        };
        return new SaTelemetry(sampled, counts, percentages);
    }

    private static int countArrayDifferences(int[] a, int[] b) {
        int diff = 0;
        for (int i = 0; i < Math.min(a.length, b.length); i++) {
            if (a[i] != b[i]) {
                diff++;
            }
        }
        return diff;
    }

    private record SaTelemetry(double[] convergence, int[] counts, double[] percentages) {}

    private static List<Host> createHosts() {
        List<Host> hosts = new ArrayList<>(HOST_COUNT);
        for (int hostIndex = 0; hostIndex < HOST_COUNT; hostIndex++) {
            double hostMips = hostIndex < HOST_COUNT / 2 ? 2000 : 2500;
            List<Pe> peList = new ArrayList<>(HOST_PES);
            for (int pe = 0; pe < HOST_PES; pe++) {
                peList.add(new PeSimple(hostMips));
            }
            hosts.add(new HostSimple(16_384, 100_000, 1_000_000, peList)
                    .setVmScheduler(new VmSchedulerSpaceShared()));
        }
        return hosts;
    }

    private static List<Vm> createVms(int vmCount) {
        List<Vm> vmList = new ArrayList<>(vmCount);
        for (int i = 0; i < vmCount; i++) {
            int type = i % VM_TYPE_MIPS.length;
            vmList.add(new VmSimple(VM_TYPE_MIPS[type], VM_TYPE_PES[type])
                    .setRam(512)
                    .setBw(1024)
                    .setSize(10_240)
                    .setCloudletScheduler(new CloudletSchedulerSpaceShared()));
        }
        return vmList;
    }

    private static List<Cloudlet> createCloudlets(long[] taskLengths) {
        List<Cloudlet> cloudletList = new ArrayList<>(taskLengths.length);
        for (long taskLength : taskLengths) {
            cloudletList.add(new CloudletSimple(taskLength, 1));
        }
        return cloudletList;
    }

    private static Scenario parseScenario(String raw) {
        for (Scenario s : Scenario.values()) {
            if (s.name().equalsIgnoreCase(raw)) {
                return s;
            }
        }
        try {
            int idx = Integer.parseInt(raw) - 1;
            Scenario[] values = Scenario.values();
            if (idx >= 0 && idx < values.length) {
                return values[idx];
            }
        } catch (NumberFormatException ignored) {
        }
        return Scenario.GOCJ_500_TASKS_50_VMS;
    }

    private static DiscreteJaya.TransformationMode parseMode(String raw) {
        for (DiscreteJaya.TransformationMode m : DiscreteJaya.TransformationMode.values()) {
            if (m.name().equalsIgnoreCase(raw)) {
                return m;
            }
        }
        return DiscreteJaya.TransformationMode.COMBINED_2;
    }

    private static int parseInt(String raw, int fallback, int min, int max) {
        if (raw == null || raw.isBlank()) {
            return fallback;
        }
        try {
            int val = Integer.parseInt(raw.trim());
            return Math.max(min, Math.min(max, val));
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private static double parseDouble(String raw, double fallback, double min, double max) {
        if (raw == null || raw.isBlank()) {
            return fallback;
        }
        try {
            double val = Double.parseDouble(raw.trim());
            return Math.max(min, Math.min(max, val));
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private static Map<String, String> parseQuery(URI uri) {
        Map<String, String> map = new HashMap<>();
        String query = uri.getRawQuery();
        if (query == null || query.isEmpty()) {
            return map;
        }
        for (String pair : query.split("&")) {
            int idx = pair.indexOf('=');
            if (idx > 0) {
                String k = URLDecoder.decode(pair.substring(0, idx), StandardCharsets.UTF_8);
                String v = URLDecoder.decode(pair.substring(idx + 1), StandardCharsets.UTF_8);
                map.put(k, v);
            }
        }
        return map;
    }

    private static void addCors(HttpExchange exchange) {
        exchange.getResponseHeaders().set("Access-Control-Allow-Origin", "*");
        exchange.getResponseHeaders().set("Access-Control-Allow-Methods", "GET, POST, OPTIONS");
    }

    private static void sendText(HttpExchange exchange, int status, String contentType, String body)
            throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", contentType);
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(bytes);
        }
    }

    private static String escapeJson(String value) {
        if (value == null) {
            return "";
        }
        return value.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    static final class SimulationReport {
        final String scenarioKey;
        final String scenarioLabel;
        final String algorithmKey;
        final String algorithmLabel;
        final int seed;
        final int taskCount;
        final int vmCount;
        final int finishedCount;
        final double actualMakespan;
        final double estimatedMakespan;
        final double preOpt2Makespan;
        final int opt2Swaps;
        final double imbalanceDegree;
        final long executionTimeMs;
        final double[] operatorRates;
        final int[] operatorSelections;
        final int[] operatorSuccesses;
        final double[] convergence;
        final double[] vmMips;
        final int[] vmPes;
        final int[] vmTaskCount;
        final double[] vmTotalMi;
        final double[] vmMaxMi;
        final double[] vmActualFinish;
        final List<Cloudlet> finishedCloudlets;

        SimulationReport(
                String scenarioKey,
                String scenarioLabel,
                String algorithmKey,
                String algorithmLabel,
                int seed,
                int taskCount,
                int vmCount,
                int finishedCount,
                double actualMakespan,
                double estimatedMakespan,
                double preOpt2Makespan,
                int opt2Swaps,
                double imbalanceDegree,
                long executionTimeMs,
                double[] operatorRates,
                int[] operatorSelections,
                int[] operatorSuccesses,
                double[] convergence,
                double[] vmMips,
                int[] vmPes,
                int[] vmTaskCount,
                double[] vmTotalMi,
                double[] vmMaxMi,
                double[] vmActualFinish,
                List<Cloudlet> finishedCloudlets) {
            this.scenarioKey = scenarioKey;
            this.scenarioLabel = scenarioLabel;
            this.algorithmKey = algorithmKey;
            this.algorithmLabel = algorithmLabel;
            this.seed = seed;
            this.taskCount = taskCount;
            this.vmCount = vmCount;
            this.finishedCount = finishedCount;
            this.actualMakespan = actualMakespan;
            this.estimatedMakespan = estimatedMakespan;
            this.preOpt2Makespan = preOpt2Makespan;
            this.opt2Swaps = opt2Swaps;
            this.imbalanceDegree = imbalanceDegree;
            this.executionTimeMs = executionTimeMs;
            this.operatorRates = operatorRates;
            this.operatorSelections = operatorSelections;
            this.operatorSuccesses = operatorSuccesses;
            this.convergence = convergence;
            this.vmMips = vmMips;
            this.vmPes = vmPes;
            this.vmTaskCount = vmTaskCount;
            this.vmTotalMi = vmTotalMi;
            this.vmMaxMi = vmMaxMi;
            this.vmActualFinish = vmActualFinish;
            this.finishedCloudlets = finishedCloudlets;
        }

        String toJson(boolean includeCloudlets) {
            StringBuilder sb = new StringBuilder(16_384);
            sb.append("{");
            sb.append("\"scenarioKey\":\"").append(escapeJson(scenarioKey)).append("\",");
            sb.append("\"scenarioLabel\":\"").append(escapeJson(scenarioLabel)).append("\",");
            sb.append("\"algorithmKey\":\"").append(escapeJson(algorithmKey)).append("\",");
            sb.append("\"algorithmLabel\":\"").append(escapeJson(algorithmLabel)).append("\",");
            sb.append("\"seed\":").append(seed).append(",");
            sb.append("\"taskCount\":").append(taskCount).append(",");
            sb.append("\"vmCount\":").append(vmCount).append(",");
            sb.append("\"finishedCount\":").append(finishedCount).append(",");
            sb.append(String.format(Locale.US, "\"actualMakespan\":%.4f,", actualMakespan));
            sb.append(String.format(Locale.US, "\"estimatedMakespan\":%.4f,", estimatedMakespan));
            sb.append(String.format(Locale.US, "\"preOpt2Makespan\":%.4f,", preOpt2Makespan));
            sb.append("\"opt2Swaps\":").append(opt2Swaps).append(",");
            sb.append(String.format(Locale.US, "\"imbalanceDegree\":%.4f,", imbalanceDegree));
            sb.append("\"executionTimeMs\":").append(executionTimeMs).append(",");

            sb.append(String.format(Locale.US, "\"operatorRates\":[%.2f,%.2f,%.2f],",
                    operatorRates[0], operatorRates[1], operatorRates[2]));
            sb.append(String.format(Locale.US, "\"operatorSelections\":[%d,%d,%d],",
                    operatorSelections[0], operatorSelections[1], operatorSelections[2]));
            sb.append(String.format(Locale.US, "\"operatorSuccesses\":[%d,%d,%d],",
                    operatorSuccesses[0], operatorSuccesses[1], operatorSuccesses[2]));

            sb.append("\"convergence\":[");
            for (int i = 0; i < convergence.length; i++) {
                if (i > 0) {
                    sb.append(",");
                }
                sb.append(String.format(Locale.US, "%.4f", convergence[i]));
            }
            sb.append("],");

            sb.append("\"vmStats\":[");
            for (int v = 0; v < vmCount; v++) {
                if (v > 0) {
                    sb.append(",");
                }
                double estTime = Math.max(
                        vmTotalMi[v] / (vmMips[v] * vmPes[v]),
                        vmMaxMi[v] / vmMips[v]);
                sb.append(String.format(
                        Locale.US,
                        "{\"vmId\":%d,\"tier\":\"V%d\",\"mips\":%.0f,\"pes\":%d,\"tasks\":%d,\"totalMi\":%.0f,\"estimatedTime\":%.2f,\"actualFinishTime\":%.2f}",
                        v, (v % 5) + 1, vmMips[v], vmPes[v], vmTaskCount[v], vmTotalMi[v], estTime, vmActualFinish[v]));
            }
            sb.append("]");

            if (includeCloudlets) {
                sb.append(",\"cloudlets\":[");
                int limit = Math.min(finishedCloudlets.size(), 250);
                for (int i = 0; i < limit; i++) {
                    if (i > 0) {
                        sb.append(",");
                    }
                    Cloudlet c = finishedCloudlets.get(i);
                    int vmId = (int) c.getVm().getId();
                    sb.append(String.format(
                            Locale.US,
                            "{\"id\":%d,\"vmId\":%d,\"tier\":\"V%d\",\"pes\":%d,\"length\":%d,\"startTime\":%.2f,\"finishTime\":%.2f,\"execTime\":%.2f}",
                            c.getId(),
                            vmId,
                            (vmId % 5) + 1,
                            c.getVm().getPesNumber(),
                            c.getLength(),
                            c.getStartTime(),
                            c.getFinishTime(),
                            c.getActualCpuTime()));
                }
                sb.append("]");
            }

            sb.append("}");
            return sb.toString();
        }
    }
}
