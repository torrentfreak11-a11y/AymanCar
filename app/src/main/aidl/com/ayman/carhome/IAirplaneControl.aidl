package com.ayman.carhome;

interface IAirplaneControl {
    boolean setEnabled(boolean enabled) = 0;
    boolean sleepScreen() = 1;
    boolean showPowerMenu() = 2;
    void destroy() = 16777114;
}
