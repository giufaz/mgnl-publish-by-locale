package com.giufaz.magnolia.localepublishing.config;

/**
 * Config entry {@code stateCache}: an entry of the column's cache not read for {@code maxIdleDays} (default 14) is dropped;
 * 0 keeps nothing.
 */
public class StateCacheConfig {

    private int maxIdleDays = 14;

    public int getMaxIdleDays() {
        return maxIdleDays;
    }

    public void setMaxIdleDays(int maxIdleDays) {
        this.maxIdleDays = maxIdleDays;
    }
}
