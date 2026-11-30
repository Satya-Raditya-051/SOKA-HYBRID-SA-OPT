package com.example;

import java.util.Arrays;
import java.util.Objects;
import java.util.Random;

/**
 * Implementasi Discrete Jaya Algorithm (DJAYA) untuk penjadwalan Cloudlet ke VM
 * pada CloudSim Plus berdasarkan jurnal:
 * Mesut Gunduz, Murat Aslan (2021), "DJAYA: A discrete Jaya algorithm for solving
 * traveling salesman problem", Applied Soft Computing 105, 107275.
 */
public class DiscreteJaya {

    public enum Operator {
        SWAP,
        SHIFT,
        SYMMETRY
    }

    public enum TransformationMode {
        SWAP("Swap"),
        SHIFT("Shift"),
        SYMMETRY("Symmetry"),
        SWAP_SHIFT("Swap + Shift (Equal Selection)"),
        SWAP_SYMMETRY("Swap + Symmetry (Equal Selection)"),
        SHIFT_SYMMETRY("Shift + Symmetry (Equal Selection)"),
        COMBINED_1("Combined 1 (Swap, Shift, Symmetry - Equal Selection)"),
        COMBINED_2("Combined 2 (Swap, Shift, Symmetry - Roulette Wheel Selection)");

        private final String label;

        TransformationMode(String label) {
            this.label = label;
        }

        public String label() {
            return label;
        }
    }

    public static final int DEFAULT_POPULATION_SIZE = 20;
    public static final int DEFAULT_MAX_EVALUATIONS = 20_000;
    public static final double DEFAULT_ST1 = 0.5;
    public static final double DEFAULT_ST2 = 0.5;

    private final double[] cloudletLength; // panjang tiap cloudlet (MI)
    private final double[] vmMips;         // MIPS per core untuk tiap VM
    private final int[] vmPes;             // jumlah core untuk tiap VM
    private final int populationSize;      // ukuran populasi (N)
    private final int maxEvaluations;      // batas maksimum evaluasi fungsi objektif (MaxFEs)
    private final double st1;              // parameter search tendency 1 (ST1)
    private final double st2;              // parameter search tendency 2 (ST2)
    private final TransformationMode transformationMode;
    private final Random random;

    private final double[] operatorWeights = {1.0, 1.0, 1.0};
    private final int[] operatorSelections = new int[Operator.values().length];
    private final int[] operatorSuccesses = new int[Operator.values().length];
    private double[] convergenceHistory = new double[0];
    private double initialBestFitness = 0.0;
    private double finalBestFitness = 0.0;

    public DiscreteJaya(double[] cloudletLength, double[] vmMips, int vmPes, long seed) {
        this(cloudletLength, vmMips, repeatedCores(vmMips.length, vmPes),
                DEFAULT_POPULATION_SIZE, DEFAULT_MAX_EVALUATIONS,
                DEFAULT_ST1, DEFAULT_ST2, TransformationMode.COMBINED_2, seed);
    }

    public DiscreteJaya(double[] cloudletLength, double[] vmMips, int[] vmPes, long seed) {
        this(cloudletLength, vmMips, vmPes,
                DEFAULT_POPULATION_SIZE, DEFAULT_MAX_EVALUATIONS,
                DEFAULT_ST1, DEFAULT_ST2, TransformationMode.COMBINED_2, seed);
    }

    public DiscreteJaya(double[] cloudletLength, double[] vmMips, int[] vmPes,
                        int populationSize, int maxEvaluations,
                        double st1, double st2, long seed) {
        this(cloudletLength, vmMips, vmPes,
                populationSize, maxEvaluations,
                st1, st2, TransformationMode.COMBINED_2, seed);
    }

    public DiscreteJaya(double[] cloudletLength, double[] vmMips, int[] vmPes,
                        int populationSize, int maxEvaluations,
                        double st1, double st2,
                        TransformationMode transformationMode, long seed) {
        if (cloudletLength == null || cloudletLength.length == 0) {
            throw new IllegalArgumentException("At least one cloudlet is required.");
        }
        if (vmMips == null || vmPes == null || vmMips.length == 0 || vmMips.length != vmPes.length) {
            throw new IllegalArgumentException("VM MIPS and core arrays must have the same non-zero length.");
        }
        if (Arrays.stream(vmMips).anyMatch(mips -> mips <= 0)
                || Arrays.stream(vmPes).anyMatch(cores -> cores <= 0)) {
            throw new IllegalArgumentException("VM MIPS and core counts must be positive.");
        }
        if (populationSize < 2) {
            throw new IllegalArgumentException("Population size (N) must be at least 2.");
        }
        if (maxEvaluations < populationSize) {
            throw new IllegalArgumentException("Max evaluations must be at least populationSize.");
        }
        if (st1 < 0.0 || st1 > 1.0 || st2 < 0.0 || st2 > 1.0) {
            throw new IllegalArgumentException("ST1 and ST2 must be in range [0.0, 1.0].");
        }

        this.cloudletLength = cloudletLength.clone();
        this.vmMips = vmMips.clone();
        this.vmPes = vmPes.clone();
        this.populationSize = populationSize;
        this.maxEvaluations = maxEvaluations;
        this.st1 = st1;
        this.st2 = st2;
        this.transformationMode = Objects.requireNonNull(transformationMode, "transformationMode");
        this.random = new Random(seed);
    }

    public int[] solve() {
        Arrays.fill(operatorWeights, 1.0);
        Arrays.fill(operatorSelections, 0);
        Arrays.fill(operatorSuccesses, 0);

        int[][] population = new int[populationSize][];
        double[] fitnessValues = new double[populationSize];

        // Sesuai jurnal DJAYA (Fig. 5 & Section 3.3):
        // Individu pertama dibuat menggunakan pendekatan Nearest Neighbor / Greedy heuristic,
        // sedangkan N - 1 individu lainnya dibuat secara acak di ruang pencarian.
        population[0] = nearestNeighborSolution();
        fitnessValues[0] = fitness(population[0]);

        for (int k = 1; k < populationSize; k++) {
            population[k] = randomSolution();
            fitnessValues[k] = fitness(population[k]);
        }

        int evaluations = populationSize;
        int bestIdx = findBestIndex(fitnessValues);
        int[] bestSolution = population[bestIdx].clone();
        double bestCost = fitnessValues[bestIdx];
        this.initialBestFitness = bestCost;

        int totalGenerations = Math.max(1, (maxEvaluations - populationSize) / populationSize);
        int sampleCount = Math.min(50, totalGenerations + 1);
        double[] history = new double[sampleCount];
        int historyIdx = 0;
        history[historyIdx++] = bestCost;
        int generation = 0;

        while (evaluations < maxEvaluations) {
            generation++;
            int currentBestIdx = findBestIndex(fitnessValues);
            int currentWorstIdx = findWorstIndex(fitnessValues);
            int[] bestIndividual = population[currentBestIdx].clone();
            int[] worstIndividual = population[currentWorstIdx].clone();

            if (fitnessValues[currentBestIdx] < bestCost) {
                bestCost = fitnessValues[currentBestIdx];
                bestSolution = bestIndividual.clone();
            }

            for (int k = 0; k < populationSize && evaluations < maxEvaluations; k++) {
                // Pemilihan solusi induk berdasarkan parameter Search Tendency ST1 dan ST2 (Fig. 5)
                int[] baseSolution;
                if (random.nextDouble() <= st1) {
                    baseSolution = population[k];
                } else if (random.nextDouble() <= st2) {
                    baseSolution = bestIndividual;
                } else {
                    baseSolution = worstIndividual;
                }

                // Pemilihan operator transformasi (Swap, Shift, atau Symmetry)
                Operator selectedOperator = selectOperator();
                operatorSelections[selectedOperator.ordinal()]++;

                // Buat kandidat solusi X'_k dengan operator transformasi terpilih
                int[] candidate = applyTransformation(baseSolution, selectedOperator, bestIndividual, worstIndividual);
                double candidateCost = fitness(candidate);
                evaluations++;

                // Greedy selection antara kandidat X'_k dan individu saat ini X_k
                if (candidateCost < fitnessValues[k]) {
                    population[k] = candidate;
                    fitnessValues[k] = candidateCost;
                    operatorWeights[selectedOperator.ordinal()] += 1.0;
                    operatorSuccesses[selectedOperator.ordinal()]++;

                    if (candidateCost < bestCost) {
                        bestCost = candidateCost;
                        bestSolution = candidate.clone();
                    }
                }
            }

            if (historyIdx < sampleCount) {
                int targetGen = (int) Math.round((double) historyIdx * totalGenerations / (sampleCount - 1));
                if (generation >= targetGen || evaluations >= maxEvaluations) {
                    history[historyIdx++] = bestCost;
                }
            }
        }

        while (historyIdx < sampleCount) {
            history[historyIdx++] = bestCost;
        }
        this.convergenceHistory = history;
        this.finalBestFitness = bestCost;

        System.out.printf("Makespan estimasi DJAYA: %.2f detik%n", bestCost);
        return bestSolution;
    }

    /**
     * Membuat individu pertama dengan pendekatan Nearest Neighbor / Greedy constructive
     * heuristic: setiap cloudlet ditempatkan secara bertahap ke VM yang menghasilkan
     * estimasi waktu selesai (makespan) paling kecil saat itu.
     */
    int[] nearestNeighborSolution() {
        int d = cloudletLength.length;
        int vmCount = vmMips.length;
        int[] sol = new int[d];
        double[] load = new double[vmCount];
        double[] maxLen = new double[vmCount];

        int startOffset = random.nextInt(d);
        for (int step = 0; step < d; step++) {
            int taskIdx = (startOffset + step) % d;
            double length = cloudletLength[taskIdx];

            int bestVm = 0;
            double bestVmCompletion = Double.POSITIVE_INFINITY;
            for (int v = 0; v < vmCount; v++) {
                double candidateLoad = load[v] + length;
                double candidateMax = Math.max(maxLen[v], length);
                double completion = Math.max(
                        candidateLoad / (vmMips[v] * vmPes[v]),
                        candidateMax / vmMips[v]);
                if (completion < bestVmCompletion) {
                    bestVmCompletion = completion;
                    bestVm = v;
                }
            }

            sol[taskIdx] = bestVm;
            load[bestVm] += length;
            maxLen[bestVm] = Math.max(maxLen[bestVm], length);
        }
        return sol;
    }

    private int[] randomSolution() {
        int[] sol = new int[cloudletLength.length];
        for (int i = 0; i < sol.length; i++) {
            sol[i] = random.nextInt(vmMips.length);
        }
        return sol;
    }

    private Operator selectOperator() {
        return switch (transformationMode) {
            case SWAP -> Operator.SWAP;
            case SHIFT -> Operator.SHIFT;
            case SYMMETRY -> Operator.SYMMETRY;
            case SWAP_SHIFT -> random.nextBoolean() ? Operator.SWAP : Operator.SHIFT;
            case SWAP_SYMMETRY -> random.nextBoolean() ? Operator.SWAP : Operator.SYMMETRY;
            case SHIFT_SYMMETRY -> random.nextBoolean() ? Operator.SHIFT : Operator.SYMMETRY;
            case COMBINED_1 -> {
                Operator[] ops = Operator.values();
                yield ops[random.nextInt(ops.length)];
            }
            case COMBINED_2 -> selectByRouletteWheel();
        };
    }

    private Operator selectByRouletteWheel() {
        double totalWeight = 0.0;
        for (double w : operatorWeights) {
            totalWeight += w;
        }
        double threshold = random.nextDouble() * totalWeight;
        double cumulative = 0.0;
        Operator[] ops = Operator.values();
        for (int i = 0; i < ops.length; i++) {
            cumulative += operatorWeights[i];
            if (threshold <= cumulative) {
                return ops[i];
            }
        }
        return Operator.SYMMETRY;
    }

    int[] applyTransformation(int[] baseSolution, Operator operator,
                              int[] bestIndividual, int[] worstIndividual) {
        return switch (operator) {
            case SWAP -> applySwap(baseSolution, bestIndividual, worstIndividual);
            case SHIFT -> applyShift(baseSolution);
            case SYMMETRY -> applySymmetry(baseSolution);
        };
    }

    /**
     * Swap transformation (Fig. 2 pada jurnal Gunduz & Aslan, 2021):
     * Memilih dua posisi berbeda secara acak dari 0..D-1 lalu menukar nilainya.
     * Jika kedua posisi kebetulan memiliki VM yang sama, posisi pertama diarahkan
     * mendekati Best atau menjauhi Worst sesuai prinsip dasar Jaya.
     */
    int[] applySwap(int[] base, int[] bestIndividual, int[] worstIndividual) {
        int[] candidate = base.clone();
        int d = candidate.length;
        if (d < 2) {
            candidate[0] = random.nextInt(vmMips.length);
            return candidate;
        }

        int x = random.nextInt(d);
        int y = random.nextInt(d - 1);
        if (y >= x) {
            y++;
        }

        int temp = candidate[x];
        candidate[x] = candidate[y];
        candidate[y] = temp;

        if (candidate[x] == candidate[y] && vmMips.length > 1) {
            if (bestIndividual != null && bestIndividual[x] != candidate[x]) {
                candidate[x] = bestIndividual[x];
            } else if (worstIndividual != null && candidate[x] == worstIndividual[x]) {
                int nextVm = random.nextInt(vmMips.length - 1);
                if (nextVm >= worstIndividual[x]) {
                    nextVm++;
                }
                candidate[x] = nextVm;
            }
        }
        return candidate;
    }

    /**
     * Shift transformation (Fig. 3 pada jurnal Gunduz & Aslan, 2021):
     * Dua posisi berbeda x dan y dipilih secara acak. Nilai pada posisi x disimpan,
     * posisi lainnya pada rentang [x, y] digeser ke kiri, lalu nilai x ditempatkan di posisi y.
     */
    int[] applyShift(int[] base) {
        int[] candidate = base.clone();
        int d = candidate.length;
        if (d < 2) {
            return candidate;
        }

        int first = random.nextInt(d);
        int second = random.nextInt(d - 1);
        if (second >= first) {
            second++;
        }

        int x = Math.min(first, second);
        int y = Math.max(first, second);

        int stored = candidate[x];
        for (int i = x; i < y; i++) {
            candidate[i] = candidate[i + 1];
        }
        candidate[y] = stored;
        return candidate;
    }

    /**
     * Symmetry transformation (Fig. 4 pada jurnal Gunduz & Aslan, 2021):
     * Dua sub-sekuens berurutan yang tidak saling tumpang tindih dipilih secara acak.
     * Masing-masing sub-sekuens dibalik (inversed) urutannya, kemudian posisi kedua
     * sub-sekuens tersebut dipertukarkan (swapped).
     */
    int[] applySymmetry(int[] base) {
        int[] candidate = base.clone();
        int d = candidate.length;
        if (d < 2) {
            return candidate;
        }
        if (d < 4) {
            int x = 0;
            int y = d - 1;
            int tmp = candidate[x];
            candidate[x] = candidate[y];
            candidate[y] = tmp;
            return candidate;
        }

        int maxSeqLen = Math.max(1, Math.min(d / 4, 25));
        int seqLen = 1 + random.nextInt(maxSeqLen);

        int firstStart = random.nextInt(d - 2 * seqLen + 1);
        int secondStart = firstStart + seqLen + random.nextInt(d - firstStart - 2 * seqLen + 1);

        for (int t = 0; t < seqLen; t++) {
            candidate[firstStart + t] = base[secondStart + seqLen - 1 - t];
            candidate[secondStart + t] = base[firstStart + seqLen - 1 - t];
        }
        return candidate;
    }

    /**
     * Estimasi makespan: dibatasi oleh beban total per VM
     * dan oleh cloudlet terpanjang pada VM tersebut (1 cloudlet = 1 core).
     */
    public double fitness(int[] sol) {
        double[] load = new double[vmMips.length];
        double[] maxLen = new double[vmMips.length];
        for (int i = 0; i < sol.length; i++) {
            int v = sol[i];
            load[v] += cloudletLength[i];
            maxLen[v] = Math.max(maxLen[v], cloudletLength[i]);
        }
        double makespan = 0;
        for (int v = 0; v < load.length; v++) {
            double byLoad = load[v] / (vmMips[v] * vmPes[v]);
            double byLongest = maxLen[v] / vmMips[v];
            makespan = Math.max(makespan, Math.max(byLoad, byLongest));
        }
        return makespan;
    }

    public int[] operatorSelections() {
        return operatorSelections.clone();
    }

    public int[] operatorSuccesses() {
        return operatorSuccesses.clone();
    }

    public double[] convergenceHistory() {
        return convergenceHistory.clone();
    }

    public double initialBestFitness() {
        return initialBestFitness;
    }

    public double finalBestFitness() {
        return finalBestFitness;
    }

    public double[] operatorSelectionPercentages() {
        int total = 0;
        for (int count : operatorSelections) {
            total += count;
        }
        double[] percentages = new double[operatorSelections.length];
        if (total == 0) {
            return percentages;
        }
        for (int i = 0; i < operatorSelections.length; i++) {
            percentages[i] = (operatorSelections[i] * 100.0) / total;
        }
        return percentages;
    }

    double[] cloudletLengths() {
        return cloudletLength.clone();
    }

    double[] vmMips() {
        return vmMips.clone();
    }

    int[] vmPes() {
        return vmPes.clone();
    }

    private static int findBestIndex(double[] fitnessValues) {
        int bestIdx = 0;
        for (int i = 1; i < fitnessValues.length; i++) {
            if (fitnessValues[i] < fitnessValues[bestIdx]) {
                bestIdx = i;
            }
        }
        return bestIdx;
    }

    private static int findWorstIndex(double[] fitnessValues) {
        int worstIdx = 0;
        for (int i = 1; i < fitnessValues.length; i++) {
            if (fitnessValues[i] > fitnessValues[worstIdx]) {
                worstIdx = i;
            }
        }
        return worstIdx;
    }

    private static int[] repeatedCores(int vmCount, int cores) {
        int[] vmPes = new int[vmCount];
        Arrays.fill(vmPes, cores);
        return vmPes;
    }
}
