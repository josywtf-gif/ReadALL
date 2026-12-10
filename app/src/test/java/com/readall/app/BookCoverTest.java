package com.readall.app;

import org.junit.Test;
import java.nio.charset.StandardCharsets;
import java.util.*;
import static org.junit.Assert.*;

public class BookCoverTest {
    @Test public void fb2SelectsReferencedBinaryNotFirstImage() throws Exception {
        String xml="<FictionBook xmlns:l='http://www.w3.org/1999/xlink'><description><title-info><author><first-name>Иван</first-name><last-name>Иванов</last-name></author><book-title>Книга</book-title><coverpage><image l:href='#cover'/></coverpage></title-info></description><binary id='other'>AQI=</binary><binary id='cover'>AwQ=</binary></FictionBook>";
        BookCover.Result result=new BookCover.Result();
        assertArrayEquals(new byte[]{3,4},BookCover.fb2(xml.getBytes(StandardCharsets.UTF_8),result));
        assertEquals("Книга",result.title);assertEquals("Иван Иванов",result.author);
    }
    @Test public void epubPrefersDeclaredCoverAndResolvesRelativePath() throws Exception {
        String xml="<package><metadata><meta name='cover' content='old'/></metadata><manifest><item id='old' href='old.jpg'/><item id='first' href='Images/cover.jpg'/><item id='actual' properties='cover-image' href='../art/real%20cover.png'/></manifest></package>";
        List<String> covers=BookCover.epubCandidates(BookSource.xml(xml.getBytes(StandardCharsets.UTF_8)),"OPS/book.opf");
        assertEquals(Arrays.asList("art/real cover.png","OPS/old.jpg","OPS/Images/cover.jpg"),covers);
    }
    @Test public void mangaCoverHasPriorityOverNumberedPage(){
        assertTrue(BookCover.coverRank("chapter/cover.jpg")<BookCover.coverRank("0001.png"));
        assertTrue(BookCover.coverRank("Обложка.jpeg")<BookCover.coverRank("page1.jpg"));
        assertEquals("",BookCover.resolve("OPS/book.opf","https://example.org/cover.jpg"));
    }
}
