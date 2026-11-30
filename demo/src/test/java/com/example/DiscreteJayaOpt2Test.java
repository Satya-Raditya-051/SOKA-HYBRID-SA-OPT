package com.example;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.Scanner;

import org.junit.Test;

public class DiscreteJayaOpt2Test {

    @Test
    public void discreteJayaProducesRepeatableResultsForSameSeed() {
        double[] lengths = {1000, 2500, 4000, 5500, 7000, 8500};
        double[] mips = {500, 1000, 1500};
        int[] pes = {1, 2, 2};

        int[] first = new DiscreteJaya(lengths, mips, pes, 10, 500, 0.5, 0.5, 7).solve();
        int[] second = new DiscreteJaya(lengths, mips, pes, 10, 500, 0.5, 0.5, 7).solve();

        assertArrayEquals(first, second);
    }

    @Test
    public void opt2ImprovesAssignmentUntilNoPairSwapHelps() {
        DiscreteJaya djaya = new DiscreteJaya(
                new double[] {10, 8, 2},
                new double[] {1, 2},
                1,
                42);
        HybridDiscreteJayaOpt2 hybrid = new HybridDiscreteJayaOpt2(djaya);
        int[] initial = {0, 1, 1};
        double initialFitness = djaya.fitness(initial);

        int[] optimized = hybrid.optimizeWithOpt2(initial);

        assertTrue(djaya.fitness(optimized) < initialFitness);
        assertArrayEquals(new int[] {0, 1, 1}, initial);
        assertArrayEquals(optimized, hybrid.optimizeWithOpt2(optimized));
    }

    @Test
    public void allEightTransformationModesProduceValidMappings() {
        double[] lengths = {1200, 3400, 5600, 7800, 2300, 4500, 6700, 8900};
        double[] mips = {500, 1000, 1500};
        int[] pes = {1, 2, 3};

        for (DiscreteJaya.TransformationMode mode : DiscreteJaya.TransformationMode.values()) {
            DiscreteJaya djaya = new DiscreteJaya(lengths, mips, pes, 10, 200, 0.5, 0.5, mode, 3);
            int[] solution = djaya.solve();
            assertEquals(lengths.length, solution.length);
            for (int vmIdx : solution) {
                assertTrue(vmIdx >= 0 && vmIdx < mips.length);
            }
        }
    }

    @Test
    public void djayaWizardRetriesInvalidSelectionsAndAcceptsSeedTen() {
        Scanner input = new Scanner("9\n1\n4\n3\n0\n10\n");

        DjayaExperimentConfig config = new DjayaExperimentWizard().prompt(input);

        assertEquals(Scenario.GOCJ_500_TASKS_50_VMS, config.scenario());
        assertEquals(DjayaAlgorithmChoice.DJAYA_OPT2, config.algorithm());
        assertEquals(10, config.seed());
    }

    @Test
    public void djayaWizardRunsSelectedHybridScenarioInCloudSim() throws IOException {
        java.io.InputStream originalInput = System.in;
        PrintStream originalOutput = System.out;
        ByteArrayOutputStream capturedOutput = new ByteArrayOutputStream();
        try {
            System.setIn(new ByteArrayInputStream("1\n3\n10\n".getBytes(StandardCharsets.UTF_8)));
            System.setOut(new PrintStream(capturedOutput, true, StandardCharsets.UTF_8));

            DjayaApp.main(new String[0]);

            String output = capturedOutput.toString(StandardCharsets.UTF_8);
            assertTrue(output.contains("Discrete JAYA + 2-opt"));
            assertTrue(output.contains("Cloudlet selesai: 500/500"));
        } finally {
            System.setIn(originalInput);
            System.setOut(originalOutput);
        }
    }

    @Test
    public void webAppSimulationReportProducesValidJsonAndMetrics() throws IOException {
        DjayaWebApp.SimulationReport report = DjayaWebApp.executeSimulation(
                Scenario.GOCJ_500_TASKS_50_VMS,
                "DJAYA_OPT2",
                1,
                10,
                500,
                0.5,
                0.5,
                DiscreteJaya.TransformationMode.COMBINED_2);

        assertEquals(500, report.finishedCount);
        assertTrue(report.actualMakespan > 0);
        assertTrue(report.estimatedMakespan <= report.preOpt2Makespan);

        String json = report.toJson(true);
        assertTrue(json.contains("\"algorithmKey\":\"DJAYA_OPT2\""));
        assertTrue(json.contains("\"vmStats\":["));
        assertTrue(json.contains("\"cloudlets\":["));
    }

    @Test
    public void webAppSupportsSimulatedAnnealingAndSaOpt2Telemetry() throws IOException {
        DjayaWebApp.SimulationReport saOpt2Report = DjayaWebApp.executeSimulation(
                Scenario.GOCJ_500_TASKS_50_VMS,
                "SA_OPT2",
                1,
                20,
                1000,
                0.5,
                0.5,
                DiscreteJaya.TransformationMode.COMBINED_2,
                100.0,
                0.01,
                0.90,
                20);

        assertEquals(500, saOpt2Report.finishedCount);
        assertTrue(saOpt2Report.actualMakespan > 0);
        assertTrue(saOpt2Report.estimatedMakespan <= saOpt2Report.preOpt2Makespan);
        assertTrue(saOpt2Report.convergence.length > 1);
        assertTrue(saOpt2Report.toJson(false).contains("\"algorithmKey\":\"SA_OPT2\""));
    }
}
