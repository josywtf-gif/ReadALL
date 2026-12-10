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
 @Test public void formats() {
  assertTrue(BookSource.supported("BOOK.EPUB"));
  assertTrue(BookSource.archive("manga.CBZ"));
  assertFalse(BookSource.supported("app.apk"));
 }
}
