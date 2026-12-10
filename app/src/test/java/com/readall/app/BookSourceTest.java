package com.readall.app;
import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;
public class BookSourceTest {
 @Test public void naturalNumbers() {
  List<String> s=new ArrayList<>(Arrays.asList("10.jpg","2.jpg","1.jpg","100.jpg"));
  s.sort(BookSource::natural);
  assertEquals(Arrays.asList("1.jpg","2.jpg","10.jpg","100.jpg"),s);
 }
 @Test public void chapters() {
  List<String> s=new ArrayList<>(Arrays.asList("chapter 10/1.jpg","chapter 2/10.jpg","chapter 2/2.jpg"));
  s.sort(BookSource::natural);
  assertEquals(Arrays.asList("chapter 2/2.jpg","chapter 2/10.jpg","chapter 10/1.jpg"),s);
 }
 @Test public void numberedFolders() {
  List<String> s=new ArrayList<>(Arrays.asList("010","2","001","11"));
  s.sort(BookSource::natural);
  assertEquals(Arrays.asList("001","2","010","11"),s);
  assertEquals("Глава 2 / Глава 10",BookSource.chapterName("02/010"));
  List<BookSource.Chapter> c=Arrays.asList(new BookSource.Chapter("1",0,3),new BookSource.Chapter("2",3,6));
  assertEquals(0,BookSource.chapterIndex(c,2));
  assertEquals(1,BookSource.chapterIndex(c,3));
  assertEquals(-1,BookSource.chapterIndex(c,6));
 }
 @Test public void formats() {
  assertTrue(BookSource.supported("BOOK.EPUB"));
  assertTrue(BookSource.archive("manga.CBZ"));
  assertFalse(BookSource.supported("app.apk"));
 }
}
