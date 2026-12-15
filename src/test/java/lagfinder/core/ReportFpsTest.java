package lagfinder.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Map;

import org.junit.Test;

import lagfinder.client.ClientDescriber;
import lagfinder.client.ClientDescriber.Task;

public class ReportFpsTest {

    private static Report frames(float frameMs, float waitMs, float cap) {
        Report report = new Report();
        report.mode = ScanMode.FPS;
        report.periods = Math.round(10_000 / frameMs);
        report.durationSec = report.periods * frameMs / 1000f;
        report.bucketSec = report.durationSec;
        report.rate = new float[] { 1000f / frameMs };
        report.avgMs = new float[] { frameMs };
        report.maxMs = new float[] { frameMs };
        report.counts = new int[] { report.periods };
        report.waitMs = new float[] { waitMs };
        report.frameCap = cap;
        return report;
    }

    @Test
    public void frameScanKeepsClientWorkAndWaitsInTheLocalReport() throws IOException {
        ClientDescriber client = new ClientDescriber();
        Describer describer = new Describer() {
            @Override
            public void describe(Node leaf) {
                client.describe(leaf);
            }

            @Override
            public boolean expects(Category category) {
                return false;
            }

            @Override
            public Map<Integer, String> dimensionNames() {
                return Map.of();
            }
        };
        ProfileSession session = new ProfileSession(ScanMode.FPS, Thread.currentThread(), 5_000_000_000L, 1, describer);
        session.startFor(ScanFocus.LAG);
        session.setFrameCap(50);
        for (int i = 0; i < 2; i++) {
            long start = session.startNanos + i * 20_000_000L;
            session.beginPeriod(start);
            session.record(Category.CHUNK_UPDATES, Task.UPLOAD_CHUNKS, 2_000_000L);
            session.record(Category.LIGHTING, Task.LIGHT_ENGINE, 500_000L);
            session.addWait(8_000_000L);
            session.endPeriod(start, 20_000_000L);
        }

        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        session.buildReport("local").write(bytes);
        Report report = Report.read(new ByteArrayInputStream(bytes.toByteArray()));
        assertEquals(ScanSide.CLIENT, report.side());
        assertEquals(ScanFocus.LAG, report.focus);
        assertEquals(2, report.periods);
        assertEquals(50, report.frameCap, 0.001);
        assertEquals(8, report.averageWaitMs(), 0.001);
        assertTrue(report.heldToLimit());
        ReportEntry mod = report.category(Category.CHUNK_UPDATES).children.get(0);
        assertEquals("Embeddium", mod.name);
        assertEquals(4, mod.totalMs, 0.001);
        assertEquals(2, mod.calls);
        assertEquals("lagfinder.frame.upload_chunks", mod.children.get(0).translationKey);
        assertTrue(mod.children.get(0).children.isEmpty());
        assertEquals(1, report.category(Category.LIGHTING).totalMs, 0.001);
    }

    @Test
    public void averageRateIsFramesOverMeasuredTime() {
        Report report = frames(10, 0, 0);
        assertEquals(100, report.averageRate(), 0.01);
        report.overheadSec = report.durationSec / 2;
        assertEquals(200, report.averageRate(), 0.01);
    }

    @Test
    public void uncappedCostIsTheRateGainedWithoutIt() {
        Report report = frames(10, 0, 0);
        assertTrue(report.costsInFps());
        assertEquals(1000 / 8.0 - 100, report.fpsCost(2), 0.01);
        assertEquals(1000 / 8.0 - 100, report.fpsCost(2, 0), 0.01);
    }

    @Test
    public void cappedFramesCountWithoutTheLimit() {
        Report report = frames(1000 / 60f, 8, 60);
        assertTrue(report.costsInFps());
        assertTrue(report.heldToLimit());
        double work = 1000 / 60.0 - 8;
        assertEquals(1000 / work, report.unlimitedRate(), 0.5);
        assertEquals(1000 / (work - 2) - 1000 / work, report.fpsCost(2), 0.5);
        assertEquals(1000 / work - 1000 / (work + 3), report.fpsDrop(1, 4), 0.5);
    }

    @Test
    public void framesSlowerThanTheCapGainUpToIt() {
        Report report = frames(25, 0, 60);
        assertTrue(report.costsInFps());
        assertEquals(1000 / 23.0 - 40, report.fpsCost(2), 0.01);
        assertEquals(60 - 40, report.fpsCost(20), 0.01);
    }

    @Test
    public void capAboveTheFramesSeenDoesNotHideTheCost() {
        Report report = frames(10, 0, 60);
        assertTrue(report.costsInFps());
        assertEquals(1000 / 8.0 - 100, report.fpsCost(2), 0.01);
        assertEquals(0, report.fpsDrop(1, 1), 0.001);
        assertEquals(100 - 1000 / 12.0, report.fpsDrop(1, 3), 0.01);
    }

    @Test
    public void framesJustAboveTheCapStillCountAsHeld() {
        Report report = frames(1000 / 61f, 8, 60);
        assertTrue(report.heldToLimit());
        double work = 1000 / 61.0 - 8;
        assertEquals(1000 / (work - 2) - 1000 / work, report.fpsCost(2), 0.5);
    }
}
