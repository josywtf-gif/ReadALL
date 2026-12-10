package com.readall.app;

import org.junit.*;
import org.junit.rules.TemporaryFolder;
import java.io.*;
import java.util.*;
import static org.junit.Assert.*;

public class MangaCacheTest {
    @Rule public TemporaryFolder folder=new TemporaryFolder();
    @Test public void reusesFilesAcrossInstances() throws Exception {
        File dir=folder.newFolder();
        List<File> tmp=new ArrayList<>();
        File first=new MangaCache(dir,100).obtain("page",()->new ByteArrayInputStream(new byte[]{1,2,3}),tmp);
        File second=new MangaCache(dir,100).obtain("page",()->{throw new IOException("Must not reload");},tmp);
        assertEquals(first,second);
        assertEquals(3,second.length());
        assertTrue(tmp.isEmpty());
    }
    @Test public void evictsOldFiles() throws Exception {
        MangaCache cache=new MangaCache(folder.newFolder(),10);
        List<File> tmp=new ArrayList<>();
        File old=cache.obtain("old",()->new ByteArrayInputStream(new byte[8]),tmp);
        old.setLastModified(1L);
        File fresh=cache.obtain("new",()->new ByteArrayInputStream(new byte[8]),tmp);
        assertFalse(old.exists());assertTrue(fresh.exists());
        cache.clear();assertFalse(fresh.exists());
    }
    @Test public void reusesFolderIndexAndClearsIt() throws Exception {
        File dir=folder.newFolder();MangaCache cache=new MangaCache(dir,100);
        byte[] index={1,2,3};cache.putIndex("folder",index);
        assertArrayEquals(index,new MangaCache(dir,100).index("folder"));
        cache.clear();assertNull(cache.index("folder"));
    }
}
