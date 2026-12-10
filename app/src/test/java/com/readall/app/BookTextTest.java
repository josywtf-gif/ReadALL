package com.readall.app;

import org.junit.Test;
import java.nio.charset.*;
import java.util.*;
import static org.junit.Assert.*;

public class BookTextTest {
    @Test public void fb2RussianWindows1251AndChapterTitles() throws Exception {
        String xml="<?xml version=\"1.0\" encoding=\"windows-1251\"?><FictionBook xmlns=\"http://www.gribuser.ru/xml/fictionbook/2.0\"><description><title-info><book-title>Не текст</book-title></title-info></description><body><section><title><p>Глава первая</p></title><p>Ёж <emphasis>читает</emphasis> книгу.</p><section><title><p>Глава вторая</p></title><p>Конец.</p></section></section></body></FictionBook>";
        List<BookText.Block> b=BookMarkup.fb2(xml.getBytes(Charset.forName("windows-1251")));
        assertEquals(4,b.size());
        assertEquals(BookText.Kind.HEADING,b.get(0).kind);
        assertEquals("Глава первая",b.get(0).text);
        assertEquals("Ёж читает книгу.",b.get(1).text);
        assertEquals(2,b.get(1).marks.get(0).style);
        assertEquals("Глава вторая",b.get(2).text);
    }
    @Test public void epubKeepsParagraphsAndEmphasis() throws Exception {
        String html="<html><head><title>Не читать</title></head><body><h1>Глава 1</h1><p>Первый <strong>абзац</strong>.</p><blockquote><p>Цитата</p></blockquote><p style='text-indent:0'>Без отступа</p></body></html>";
        List<BookText.Block> b=BookMarkup.epub(html.getBytes(StandardCharsets.UTF_8));
        assertEquals(4,b.size());assertEquals(BookText.Kind.HEADING,b.get(0).kind);
        assertEquals(BookText.Kind.PARAGRAPH,b.get(1).kind);assertEquals(1,b.get(1).marks.get(0).style);
        assertEquals(BookText.Kind.QUOTE,b.get(2).kind);assertEquals(BookText.Kind.NO_INDENT,b.get(3).kind);
    }
    @Test public void pdfUnwrapsBrokenWordsButKeepsCommonCompounds(){
        String s="Глава 1\n\nЭто про-\nграмма, которая по-\nпрежнему работает.\n\nНовый абзац.";
        List<BookText.Block> b=BookText.plain(s,true);
        assertEquals(3,b.size());
        assertEquals(BookText.Kind.HEADING,b.get(0).kind);
        assertEquals("Это программа, которая по-прежнему работает.",b.get(1).text);
        assertEquals("Новый абзац.",b.get(2).text);
    }
    @Test public void longParagraphContinuesWithoutNewIndent(){
        String text=String.join("",Collections.nCopies(3000,"слово "));
        List<BookText> pages=BookText.paginate(Collections.singletonList(new BookText.Block(text,BookText.Kind.PARAGRAPH)));
        assertTrue(pages.size()>1);assertEquals(BookText.Kind.PARAGRAPH,pages.get(0).blocks.get(0).kind);
        assertEquals(BookText.Kind.CONTINUATION,pages.get(1).blocks.get(0).kind);
        StringBuilder all=new StringBuilder();for(BookText p:pages)all.append(p.text);assertEquals(text,all.toString());
    }
}
