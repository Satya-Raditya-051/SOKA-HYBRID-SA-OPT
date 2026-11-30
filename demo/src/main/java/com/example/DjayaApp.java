package com.example;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Scanner;

import org.cloudsimplus.brokers.DatacenterBroker;
import org.cloudsimplus.brokers.DatacenterBrokerSimple;
import org.cloudsimplus.builders.tables.CloudletsTableBuilder;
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

public class DjayaApp {

    private static final double[] VM_TYPE_MIPS = {500, 800, 1000, 1300, 1600};
    private static final int[] VM_TYPE_PES = {1, 1, 2, 2, 3};
    private static final int HOST_COUNT = 20;
    private static final int HOST_PES = 6;

    public static void main(String[] args) throws IOException {
        DjayaExperimentConfig config = new DjayaExperimentWizard().prompt(new Scanner(System.in));
        long[] taskLengths = new WorkloadLoader().load(config.scenario());
        runExperiment(config, taskLengths);
    }

    private static void runExperiment(DjayaExperimentConfig config, long[] taskLengths) {
        CloudSimPlus simulation = new CloudSimPlus();
        List<Host> hosts = createHosts();
        new DatacenterSimple(simulation, hosts);

        DatacenterBroker broker = new DatacenterBrokerSimple(simulation);
        List<Vm> vmList = createVms(config.scenario().vmCount());
        List<Cloudlet> cloudletList = createCloudlets(taskLengths);

        if (config.algorithm() != DjayaAlgorithmChoice.BASELINE) {
            double[] lengths = new double[taskLengths.length];
            for (int i = 0; i < taskLengths.length; i++) {
                lengths[i] = taskLengths[i];
            }
            double[] vmMips = new double[vmList.size()];
            int[] vmPes = new int[vmList.size()];
            for (int i = 0; i < vmList.size(); i++) {
                int type = i % VM_TYPE_MIPS.length;
                vmMips[i] = VM_TYPE_MIPS[type];
                vmPes[i] = VM_TYPE_PES[type];
            }

            // Parameter DJAYA merujuk hasil analisis parameter pada jurnal Gunduz & Aslan (2021):
            // N = 20, ST1 = 0.5, ST2 = 0.5, Mode Transformasi = Combined 2 (Roulette Wheel Selection)
            DiscreteJaya djaya = new DiscreteJaya(
                    lengths,
                    vmMips,
                    vmPes,
                    DiscreteJaya.DEFAULT_POPULATION_SIZE,
                    DiscreteJaya.DEFAULT_MAX_EVALUATIONS,
                    DiscreteJaya.DEFAULT_ST1,
                    DiscreteJaya.DEFAULT_ST2,
                    DiscreteJaya.TransformationMode.COMBINED_2,
                    config.seed());

            int[] mapping = config.algorithm() == DjayaAlgorithmChoice.DJAYA_OPT2
                    ? new HybridDiscreteJayaOpt2(djaya).solve()
                    : djaya.solve();

            double[] rates = djaya.operatorSelectionPercentages();
            System.out.printf("Rasio seleksi operator Roulette Wheel -> Swap: %.1f%% | Shift: %.1f%% | Symmetry: %.1f%%%n",
                    rates[0], rates[1], rates[2]);

            for (int i = 0; i < cloudletList.size(); i++) {
                cloudletList.get(i).setVm(vmList.get(mapping[i]));
            }
        }

        broker.submitVmList(vmList);
        broker.submitCloudletList(cloudletList);
        simulation.start();
        new CloudletsTableBuilder(broker.getCloudletFinishedList()).build();

        double makespan = broker.getCloudletFinishedList().stream()
                .mapToDouble(Cloudlet::getFinishTime)
                .max()
                .orElse(0);
        System.out.printf("%nSkenario: %s%nAlgoritma: %s | Seed: %d%n",
                config.scenario().label(), config.algorithm().label(), config.seed());
        System.out.printf("Cloudlet selesai: %d/%d | Makespan simulasi: %.2f detik%n",
                broker.getCloudletFinishedList().size(), taskLengths.length, makespan);
    }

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
}
