package com.example;

import java.util.Arrays;
import java.util.Objects;

/**
 * Menggabungkan algoritma Discrete Jaya (DJAYA) dengan local search 2-opt
 * pada individu terbaik setelah kondisi terminasi DJAYA terpenuhi,
 * sesuai flowchart Fig. 5 pada jurnal Gunduz & Aslan (2021).
 */
public final class HybridDiscreteJayaOpt2 {

    private final DiscreteJaya discreteJaya;
    private int opt2SwapCount = 0;
    private double preOpt2Fitness = 0.0;
    private double postOpt2Fitness = 0.0;

    public HybridDiscreteJayaOpt2(DiscreteJaya discreteJaya) {
        this.discreteJaya = Objects.requireNonNull(discreteJaya, "discreteJaya");
    }

    public int[] solve() {
        int[] djayaSolution = discreteJaya.solve();
        this.preOpt2Fitness = discreteJaya.fitness(djayaSolution);
        int[] optimizedSolution = optimizeWithOpt2(djayaSolution);
        this.postOpt2Fitness = discreteJaya.fitness(optimizedSolution);
        System.out.printf("Makespan estimasi DJAYA + 2-opt: %.2f detik%n", postOpt2Fitness);
        return optimizedSolution;
    }

    public int opt2SwapCount() {
        return opt2SwapCount;
    }

    public double preOpt2Fitness() {
        return preOpt2Fitness;
    }

    public double postOpt2Fitness() {
        return postOpt2Fitness;
    }

    int[] optimizeWithOpt2(int[] initialSolution) {
        this.opt2SwapCount = 0;
        int[] current = initialSolution.clone();
        double[] cloudletLengths = discreteJaya.cloudletLengths();
        double[] vmMips = discreteJaya.vmMips();
        int[] vmPes = discreteJaya.vmPes();
        SearchState state = createState(current, cloudletLengths, vmMips, vmPes);

        while (true) {
            int bestFirst = -1;
            int bestSecond = -1;
            double bestFitness = state.fitness;
            int[] topVmIndices = topThreeVmIndices(state.vmMakespan);

            for (int first = 0; first < current.length - 1; first++) {
                for (int second = first + 1; second < current.length; second++) {
                    int firstVm = current[first];
                    int secondVm = current[second];
                    if (firstVm == secondVm) {
                        continue;
                    }

                    double firstMax = state.maxLength[firstVm];
                    if (state.maxIndex[firstVm] == first) {
                        firstMax = state.secondMaxLength[firstVm];
                    }
                    firstMax = Math.max(firstMax, cloudletLengths[second]);

                    double secondMax = state.maxLength[secondVm];
                    if (state.maxIndex[secondVm] == second) {
                        secondMax = state.secondMaxLength[secondVm];
                    }
                    secondMax = Math.max(secondMax, cloudletLengths[first]);

                    double firstLoad = state.load[firstVm]
                            - cloudletLengths[first] + cloudletLengths[second];
                    double secondLoad = state.load[secondVm]
                            - cloudletLengths[second] + cloudletLengths[first];

                    double candidateFitness = Math.max(
                            maxUnchangedVmMakespan(topVmIndices, state.vmMakespan, firstVm, secondVm),
                            Math.max(vmMakespan(firstLoad, firstMax, firstVm, vmMips, vmPes),
                                    vmMakespan(secondLoad, secondMax, secondVm, vmMips, vmPes)));
                    if (candidateFitness < bestFitness) {
                        bestFirst = first;
                        bestSecond = second;
                        bestFitness = candidateFitness;
                    }
                }
            }

            if (bestFirst < 0) {
                return current;
            }

            int assignment = current[bestFirst];
            current[bestFirst] = current[bestSecond];
            current[bestSecond] = assignment;
            this.opt2SwapCount++;
            state = createState(current, cloudletLengths, vmMips, vmPes);
        }
    }

    private static SearchState createState(int[] assignment, double[] cloudletLengths,
                                           double[] vmMips, int[] vmPes) {
        double[] load = new double[vmMips.length];
        double[] maxLength = new double[vmMips.length];
        double[] secondMaxLength = new double[vmMips.length];
        int[] maxIndex = new int[vmMips.length];
        Arrays.fill(maxIndex, -1);

        for (int task = 0; task < assignment.length; task++) {
            int vm = assignment[task];
            double length = cloudletLengths[task];
            load[vm] += length;
            if (length >= maxLength[vm]) {
                secondMaxLength[vm] = maxLength[vm];
                maxLength[vm] = length;
                maxIndex[vm] = task;
            } else if (length > secondMaxLength[vm]) {
                secondMaxLength[vm] = length;
            }
        }

        double[] vmMakespan = new double[vmMips.length];
        double fitness = 0;
        for (int vm = 0; vm < vmMips.length; vm++) {
            vmMakespan[vm] = vmMakespan(load[vm], maxLength[vm], vm, vmMips, vmPes);
            fitness = Math.max(fitness, vmMakespan[vm]);
        }

        return new SearchState(load, maxLength, secondMaxLength, maxIndex, vmMakespan, fitness);
    }

    private static double vmMakespan(double load, double maxLength, int vm,
                                     double[] vmMips, int[] vmPes) {
        return Math.max(load / (vmMips[vm] * vmPes[vm]), maxLength / vmMips[vm]);
    }

    private static int[] topThreeVmIndices(double[] vmMakespan) {
        int[] top = {-1, -1, -1};
        for (int vm = 0; vm < vmMakespan.length; vm++) {
            for (int position = 0; position < top.length; position++) {
                if (top[position] < 0 || vmMakespan[vm] > vmMakespan[top[position]]) {
                    for (int shift = top.length - 1; shift > position; shift--) {
                        top[shift] = top[shift - 1];
                    }
                    top[position] = vm;
                    break;
                }
            }
        }
        return top;
    }

    private static double maxUnchangedVmMakespan(int[] topVmIndices, double[] vmMakespan,
                                                  int firstVm, int secondVm) {
        for (int vm : topVmIndices) {
            if (vm >= 0 && vm != firstVm && vm != secondVm) {
                return vmMakespan[vm];
            }
        }
        return 0;
    }

    private static final class SearchState {
        private final double[] load;
        private final double[] maxLength;
        private final double[] secondMaxLength;
        private final int[] maxIndex;
        private final double[] vmMakespan;
        private final double fitness;

        private SearchState(double[] load, double[] maxLength, double[] secondMaxLength,
                            int[] maxIndex, double[] vmMakespan, double fitness) {
            this.load = load;
            this.maxLength = maxLength;
            this.secondMaxLength = secondMaxLength;
            this.maxIndex = maxIndex;
            this.vmMakespan = vmMakespan;
            this.fitness = fitness;
        }
    }
}
