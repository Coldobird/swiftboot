//! A small lock that stays out of the kernel unless a thread really has to wait. Another thread may release it.
use crate::windows::{WaitOnAddress, WakeByAddressSingle, INFINITE};
use std::hint::spin_loop;
use std::ptr::from_ref;
use std::sync::atomic::{
    AtomicU32,
    Ordering::{Acquire, Relaxed, Release},
};

const FREE: u32 = 0;
const HELD: u32 = 1;
const HELD_WITH_WAITERS: u32 = 2;
/// The sections this lock guards take well under a microsecond.
const SPINS: u32 = 200;

pub struct Lock(AtomicU32);

impl Lock {
    pub const fn new() -> Self {
        Lock(AtomicU32::new(FREE))
    }

    #[inline]
    pub fn acquire(&self) {
        if self.0.compare_exchange(FREE, HELD, Acquire, Relaxed).is_err() {
            self.acquire_contended();
        }
    }

    #[cold]
    fn acquire_contended(&self) {
        for _ in 0..SPINS {
            if self.0.load(Relaxed) == FREE && self.0.compare_exchange_weak(FREE, HELD, Acquire, Relaxed).is_ok() {
                return;
            }
            spin_loop();
        }
        while self.0.swap(HELD_WITH_WAITERS, Acquire) != FREE {
            let expected = HELD_WITH_WAITERS;
            unsafe { WaitOnAddress(self.0.as_ptr().cast(), from_ref(&expected).cast(), size_of::<u32>(), INFINITE) };
        }
    }

    #[inline]
    pub fn release(&self) {
        if self.0.swap(FREE, Release) == HELD_WITH_WAITERS {
            unsafe { WakeByAddressSingle(self.0.as_ptr().cast()) };
        }
    }
}
