package com.multiclone.virtualprobe;

interface IGuest {
    int uid();
    int pid();
    void start(in ParcelFileDescriptor testApk, String savedState);
    String exchange(String nextState);
    boolean canRead(String path);
}
