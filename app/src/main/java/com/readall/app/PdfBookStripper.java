package com.readall.app;

import com.tom_roush.pdfbox.text.PDFTextStripper;
import com.tom_roush.pdfbox.text.TextPosition;
import com.tom_roush.pdfbox.pdmodel.PDDocument;
import java.io.IOException;
import java.util.*;

final class PdfBookStripper extends PDFTextStripper {
    private static final class Line {
        final String text;
        final float size;
        Line(String t,float s){text=t;size=s;}
    }
    private final ArrayList<Line> lines=new ArrayList<>();
    private final StringBuilder line=new StringBuilder();
    private double fontSum;
    private int glyphs;
    PdfBookStripper() throws IOException {
        super();setSortByPosition(true);
        setLineSeparator("\n");setParagraphEnd("\n\n");
    }
    @Override protected void writeString(String text,List<TextPosition> positions) throws IOException {
        line.append(text);
        for(TextPosition p:positions){float size=p.getFontSizeInPt();if(size>0&&Float.isFinite(size)){fontSum+=size;glyphs++;}}
        super.writeString(text,positions);
    }
    @Override protected void writeWordSeparator() throws IOException {
        line.append(' ');super.writeWordSeparator();
    }
    @Override protected void writeLineSeparator() throws IOException {
        finish();super.writeLineSeparator();
    }
    @Override protected void writeParagraphEnd() throws IOException {
        finish();if(!lines.isEmpty()&&!lines.get(lines.size()-1).text.isEmpty())lines.add(new Line("",0));
        super.writeParagraphEnd();
    }
    private void finish(){
        if(line.length()>0){
            String text=line.toString();
            if(!text.trim().isEmpty())lines.add(new Line(text,glyphs==0?0:(float)(fontSum/glyphs)));
        }
        line.setLength(0);fontSum=0;glyphs=0;
    }
    List<BookText.Block> readPage(PDDocument doc,int page) throws IOException {
        setStartPage(page);setEndPage(page);
        String raw=getText(doc);finish();
        if(lines.isEmpty())return BookText.plain(raw,true);
        ArrayList<Float> sizes=new ArrayList<>();
        for(Line l:lines)if(l.size>0&&!l.text.trim().isEmpty()){
            int weight=Math.max(1,Math.min(20,l.text.length()/8));
            for(int i=0;i<weight;i++)sizes.add(l.size);
        }
        Collections.sort(sizes);float median=sizes.isEmpty()?0:sizes.get(sizes.size()/2);
        ArrayList<BookText.Block> result=new ArrayList<>();StringBuilder paragraph=new StringBuilder();
        for(Line l:lines){
            String t=BookText.clean(l.text);
            boolean title=BookText.heading(t)||median>0&&l.size>=median*1.22f&&t.length()>2&&t.length()<=100&&!t.endsWith(",");
            if(t.isEmpty()||title){flush(result,paragraph);if(title&&!t.isEmpty())result.add(new BookText.Block(t,BookText.Kind.HEADING));}
            else{if(paragraph.length()>0)paragraph.append('\n');paragraph.append(l.text);}
        }
        flush(result,paragraph);return result;
    }
    private static void flush(List<BookText.Block> result,StringBuilder p){
        if(p.length()==0)return;
        String t=BookText.unwrap(p.toString());
        if(!t.isEmpty())result.add(new BookText.Block(t,BookText.Kind.PARAGRAPH));
        p.setLength(0);
    }
}
