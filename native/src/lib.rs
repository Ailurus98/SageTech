#![cfg_attr(target_os = "android", no_std)]

#[cfg(target_os = "android")]
#[panic_handler]
fn panic(_: &core::panic::PanicInfo) -> ! {
    // No unwinding across JNI. The engine uses bounded, allocation-free arithmetic.
    loop {
        core::hint::spin_loop()
    }
}

#[derive(Clone, Copy)]
struct Sample {
    ms: i64,
    y: i32,
    dy: i32,
    max_y: i32,
}

#[derive(Default)]
struct Motion {
    previous: Option<Sample>,
}
impl Motion {
    // Zero means ignored, -1 means unsupported, positive is vertical pixels.
    fn sample(&mut self, s: Sample, dx: i32, height: i32) -> i32 {
        if s.ms < 0 || height <= 0 {
            return 0;
        }
        let mut change = 0;
        let mut stable = false;
        if let Some(prev) = self.previous {
            if s.ms < prev.ms || (s.ms == prev.ms && s.y == prev.y && s.dy == prev.dy) {
                return 0;
            }
            let age = s.ms - prev.ms;
            let bounded = s.max_y > 0 && prev.max_y > 0;
            // Virtual lists may publish a moving upper bound (offset plus
            // a constant margin). This preserves position continuity on reversal.
            let moving_bound = bounded
                && s.max_y > s.y
                && prev.max_y > prev.y
                && i64::from(s.max_y) - i64::from(s.y) == i64::from(prev.max_y) - i64::from(prev.y);
            let valid = s.y >= 0
                && prev.y >= 0
                && (!bounded
                    || moving_bound
                    || (s.max_y == prev.max_y && s.y <= s.max_y && prev.y <= prev.max_y));
            if age < 1500 && valid {
                change = s.y - prev.y;
                // Use positions for coalesced callbacks only on a continuous,
                // bounded surface. A list resize must not become scroll distance.
                stable =
                    bounded && !moving_bound && (1..=500).contains(&age) && change.abs() <= height;
            }
        }
        if matches!(s.dy, -1 | 0) && dx != -1 && dx != 0 {
            self.previous = None;
            return 0;
        }
        self.previous = Some(s);
        let pixels = if s.dy == -1 {
            if change == 0 {
                return -1;
            }
            change
        } else if stable
            && (s.dy == 0
                || (change.signum() == s.dy.signum()
                    && change.unsigned_abs() > s.dy.unsigned_abs()))
        {
            // A partial delta and the offset change describe the same movement.
            // Never add them together or cancel a reversal.
            change
        } else {
            s.dy
        };
        let amount = i64::from(pixels).abs();
        if amount > i64::from(height) * 3 || amount > i64::from(i32::MAX) {
            // A discontinuity cannot anchor a future fallback position.
            self.previous = None;
            return -1;
        }
        amount as i32
    }
}

#[derive(Default)]
struct Batch {
    total: f64,
    app: f64,
    readings: i32,
    skipped: i32,
}
impl Batch {
    fn record(&mut self, pixels: i32, dpi: f32, goal: i32) -> i32 {
        if pixels == 0 {
            return 0;
        }
        if pixels < 0 || !dpi.is_finite() || dpi <= 0.0 {
            self.skipped = self.skipped.saturating_add(1);
            return 0;
        }
        let distance = f64::from(pixels) * 0.0254 / f64::from(dpi);
        let before = self.total;
        self.total += distance;
        self.app += distance;
        self.readings = self.readings.saturating_add(1);
        for pct in [100, 75, 50] {
            let threshold = f64::from(goal) * f64::from(pct) / 100.0;
            if before < threshold && self.total >= threshold {
                return pct;
            }
        }
        0
    }
}

// One Android accessibility service per process. No Java references or pointers
// are retained. The framework calls these methods serially on the main thread.
static MOTION: spin::Mutex<Motion> = spin::Mutex::new(Motion { previous: None });
static BATCH: spin::Mutex<Batch> = spin::Mutex::new(Batch {
    total: 0.,
    app: 0.,
    readings: 0,
    skipped: 0,
});

#[no_mangle]
pub extern "system" fn Java_com_example_sagetech_Meter_reset(_: usize, _: usize) {
    MOTION.lock().previous = None;
}
#[no_mangle]
pub extern "system" fn Java_com_example_sagetech_Meter_sample(
    _: usize,
    _: usize,
    ms: i64,
    y: i32,
    dy: i32,
    dx: i32,
    height: i32,
    max_y: i32,
) -> i32 {
    MOTION
        .lock()
        .sample(Sample { ms, y, dy, max_y }, dx, height)
}
#[no_mangle]
pub extern "system" fn Java_com_example_sagetech_Meter_begin(
    _: usize,
    _: usize,
    total: f32,
    app: f32,
    readings: i32,
    skipped: i32,
) {
    *BATCH.lock() = Batch {
        total: f64::from(total),
        app: f64::from(app),
        readings,
        skipped,
    };
}
#[no_mangle]
pub extern "system" fn Java_com_example_sagetech_Meter_record(
    _: usize,
    _: usize,
    pixels: i32,
    dpi: f32,
    goal: i32,
) -> i32 {
    BATCH.lock().record(pixels, dpi, goal)
}
#[no_mangle]
pub extern "system" fn Java_com_example_sagetech_Meter_total(_: usize, _: usize) -> f32 {
    BATCH.lock().total as f32
}
#[no_mangle]
pub extern "system" fn Java_com_example_sagetech_Meter_appTotal(_: usize, _: usize) -> f32 {
    BATCH.lock().app as f32
}
#[no_mangle]
pub extern "system" fn Java_com_example_sagetech_Meter_readings(_: usize, _: usize) -> i32 {
    BATCH.lock().readings
}
#[no_mangle]
pub extern "system" fn Java_com_example_sagetech_Meter_skipped(_: usize, _: usize) -> i32 {
    BATCH.lock().skipped
}

#[cfg(test)]
mod tests {
    use super::*;
    fn sample(m: &mut Motion, ms: i64, y: i32, dy: i32) -> i32 {
        m.sample(
            Sample {
                ms,
                y,
                dy,
                max_y: -1,
            },
            0,
            1000,
        )
    }
    #[test]
    fn positions_reversal_duplicate_and_idle() {
        let mut m = Motion::default();
        for (ms, y, dy, expected) in [
            (1, 400, -1, -1),
            (2, 450, -1, 50),
            (3, 350, -1, 100),
            (3, 350, -1, 0),
            (4, 500, -42, 42),
            (5, 500, 0, 0),
            (2000, 800, -1, -1),
            (2001, 5000, -1, -1),
            (2002, -1, i32::MIN, -1),
            (2003, -1, 120, 120),
        ] {
            assert_eq!(sample(&mut m, ms, y, dy), expected);
        }
    }
    #[test]
    fn stale_events_do_not_rewind() {
        let mut m = Motion::default();
        sample(&mut m, 10, 300, -1);
        assert_eq!(sample(&mut m, 8, 100, 200), 0);
        assert_eq!(sample(&mut m, 11, 305, -1), 5);
    }
    #[test]
    fn horizontal_breaks_continuity() {
        let mut m = Motion::default();
        sample(&mut m, 1, 100, -1);
        assert_eq!(
            m.sample(
                Sample {
                    max_y: -1,
                    ms: 2,
                    y: 200,
                    dy: -1
                },
                8,
                1000
            ),
            0
        );
        assert_eq!(sample(&mut m, 3, 300, -1), -1);
    }
    #[test]
    fn jump_does_not_generate_return_trip() {
        let mut m = Motion::default();
        assert_eq!(sample(&mut m, 1, 1000, 3200), -1);
        assert_eq!(sample(&mut m, 2, 300, -1), -1);
    }
    #[test]
    fn thresholds_and_skips() {
        let mut b = Batch::default();
        assert_eq!(b.record(5001, 254., 1), 50);
        assert_eq!(b.record(2500, 254., 1), 75);
        assert_eq!(b.record(2500, 254., 1), 100);
        assert_eq!(b.record(100, 254., 1), 0);
        b.record(-1, 254., 1);
        b.record(10, f32::NAN, 1);
        assert_eq!((b.readings, b.skipped), (4, 2));
        assert_eq!(b.total, b.app);
        assert_eq!(Batch::default().record(11000, 254., 1), 100);
    }
    #[test]
    fn native_boundary_reset_and_restore() {
        Java_com_example_sagetech_Meter_begin(0, 0, 3., 1., 20, 4);
        Java_com_example_sagetech_Meter_record(0, 0, 10000, 254., 50);
        assert_eq!(Java_com_example_sagetech_Meter_total(0, 0), 4.);
        assert_eq!(Java_com_example_sagetech_Meter_appTotal(0, 0), 2.);
        assert_eq!(Java_com_example_sagetech_Meter_readings(0, 0), 21);
        assert_eq!(Java_com_example_sagetech_Meter_skipped(0, 0), 4);
        Java_com_example_sagetech_Meter_sample(0, 0, 1, 25, -1, 0, 1000, -1);
        Java_com_example_sagetech_Meter_reset(0, 0);
        assert_eq!(
            Java_com_example_sagetech_Meter_sample(0, 0, 2, 75, -1, 0, 1000, -1),
            -1
        );
    }
    #[test]
    fn replay_minute_with_storage_round_trips() {
        for hz in [5, 20, 60] {
            let mut b = Batch::default();
            let mut reference = 0.0;
            let mut saves = 0;
            for i in 0..60 * hz {
                let pixels = if i % 13 == 0 { -1 } else { 32 + i % 400 };
                let dpi = if i < 30 * hz { 420.0 } else { 411.0 };
                b.record(pixels, dpi, 50);
                if pixels > 0 {
                    reference += f64::from(pixels) * 0.0254 / f64::from(dpi);
                }
                if (i + 1) % (3 * hz) == 0 {
                    b.total = f64::from(b.total as f32);
                    b.app = f64::from(b.app as f32);
                    saves += 1;
                }
            }
            assert_eq!(saves, 20);
            assert_eq!(b.readings + b.skipped, hz * 60);
            assert_eq!(b.total, b.app);
            assert!((b.total - reference).abs() < 0.0001);
        }
    }
    #[test]
    fn coalesced_offsets_recover_known_travel() {
        let mut m = Motion::default();
        let mut sum = 0;
        for (ms, y, dy, expected) in [
            (0, 100, 0, 0),
            (80, 180, 20, 80),
            (160, 240, 0, 60),
            (240, 200, -10, 40),
            (320, 220, 20, 20),
            (400, 220, 0, 0),
        ] {
            let px = m.sample(
                Sample {
                    ms,
                    y,
                    dy,
                    max_y: 900,
                },
                0,
                1000,
            );
            assert_eq!(px, expected);
            sum += px;
        }
        assert_eq!(sum, 200);
    }
    #[test]
    fn resized_stale_and_unbounded_offsets_are_not_amplified() {
        let mut m = Motion::default();
        for (ms, y, dy, max_y, expected) in [
            (0, 0, 0, 800, 0),
            (60, 400, 5, 900, 5),
            (120, 500, -5, 900, 5),
            (800, 660, 10, 900, 10),
            (860, 750, 0, -1, 0),
            (920, 1700, 0, 900, 0),
            (980, 400, -1, 900, -1),
            (1040, 500, -1, 1800, -1),
        ] {
            assert_eq!(m.sample(Sample { ms, y, dy, max_y }, 0, 1000), expected);
        }
    }
    #[test]
    fn zero_vertical_carousel_cannot_bridge_offsets() {
        let mut m = Motion::default();
        for (ms, y, dx) in [(0, 10, 0), (100, 300, 50), (200, 50, 0)] {
            assert_eq!(
                m.sample(
                    Sample {
                        ms,
                        y,
                        dy: 0,
                        max_y: 1000
                    },
                    dx,
                    1000
                ),
                0
            );
        }
    }
    #[test]
    fn moving_range_from_android_settings() {
        let mut m = Motion::default();
        for (ms, y, expected) in [
            (0, 1643, -1),
            (136, 2539, 896),
            (415, 3000, 461),
            (941, 4039, 1039),
            (1022, 4619, 580),
            (2313, 4594, 25),
            (2431, 4552, 42),
        ] {
            assert_eq!(
                m.sample(
                    Sample {
                        ms,
                        y,
                        dy: -1,
                        max_y: y + 100
                    },
                    -1,
                    2280
                ),
                expected
            );
        }
    }
}
