package org.duckcatmine.apocalypse.survival;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.stream.DoubleStream;
import org.junit.jupiter.api.Test;

class JetpackServiceTest {
    @Test void unusableResiduesCannotCombineIntoThrust() {
        assertEquals(new JetpackService.Gauge(true, false, 0),
                JetpackService.wornGauge(true, DoubleStream.of(0, .01, .01, .005)));
    }

    @Test void reportsTheSameUsableReserveAtRestAndUnderThrust() {
        double[] cans = { .01, 2.291, 1.662, .5 };
        assertEquals(new JetpackService.Gauge(true, false, 4.45),
                JetpackService.wornGauge(false, DoubleStream.of(cans)));
        assertEquals(new JetpackService.Gauge(true, true, 4.45),
                JetpackService.wornGauge(true, DoubleStream.of(cans)));
    }
}
