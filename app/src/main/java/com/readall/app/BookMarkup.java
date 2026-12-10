package com.readall.app;

import org.jsoup.Jsoup;
import org.jsoup.nodes.*;
import org.jsoup.parser.Parser;
import java.io.*;
import java.util.*;

final class BookMarkup {
    private static String tag(Element e){
        String name=e.normalName().toLowerCase(Locale.ROOT);
        int colon=name.indexOf(':');return colon<0?name:name.substring(colon+1);
    }
    static List<BookText.Block> fb2(byte[] bytes) throws IOException {
        Document doc=Jsoup.parse(new ByteArrayInputStream(bytes),null,"",Parser.xmlParser());
        ArrayList<BookText.Block> out=new ArrayList<>();
        Element root=null;
        for(Element e:doc.getAllElements())if(tag(e).equals("fictionbook")){root=e;break;}
        if(root==null)throw new IOException("Некорректный FB2");
        for(Element e:root.children())if(tag(e).equals("body"))walk(e,out,BookText.Kind.PARAGRAPH);
        return out;
    }
    static List<BookText.Block> epub(byte[] bytes) throws IOException {
        Document doc=Jsoup.parse(new ByteArrayInputStream(bytes),null,"");
        ArrayList<BookText.Block> out=new ArrayList<>();
        walk(doc.body(),out,BookText.Kind.PARAGRAPH);return out;
    }
    static boolean skip(String t){
        return Arrays.asList("script","style","head","metadata","description","binary","svg","img","image","iframe","object","noscript").contains(t);
    }
    private static boolean blockTag(String t){
        return Arrays.asList("p","title","subtitle","h1","h2","h3","h4","h5","h6","section","div","article","blockquote","cite","epigraph","poem","stanza","v","li","ol","ul","pre","table","tr","td","th","body","text-author","empty-line","hr","figure","figcaption","header","footer","aside","main","address","dl","dt","dd").contains(t);
    }
    private static BookText.Kind styleKind(Element e,BookText.Kind inherited){
        String t=tag(e),style=e.attr("style").toLowerCase(Locale.ROOT).replaceAll("\\s+","");
        String cls=e.className().toLowerCase(Locale.ROOT);
        if(t.equals("title")||t.equals("h1")||t.equals("h2")||cls.matches(".*\\b(chapter-title|chaptertitle)\\b.*"))return BookText.Kind.HEADING;
        if(t.equals("subtitle")||t.matches("h[3-6]"))return BookText.Kind.SUBHEADING;
        if(t.equals("blockquote")||t.equals("cite")||t.equals("epigraph"))return BookText.Kind.QUOTE;
        if(t.equals("poem")||t.equals("stanza")||t.equals("v")||t.equals("pre"))return BookText.Kind.VERSE;
        if(t.equals("text-author")||style.contains("text-align:right")||e.attr("align").equalsIgnoreCase("right"))return BookText.Kind.RIGHT;
        if(style.contains("text-align:center")||e.attr("align").equalsIgnoreCase("center"))return BookText.Kind.CENTER;
        if(style.matches(".*text-indent:0(?:px|em|rem|pt|%)?(?:;|$).*")||t.equals("li")||t.equals("figcaption"))return BookText.Kind.NO_INDENT;
        return inherited;
    }
    private static void walk(Element e,List<BookText.Block> out,BookText.Kind inherited){
        String t=tag(e);if(skip(t)||t.equals("empty-line")||t.equals("hr"))return;
        BookText.Kind kind=styleKind(e,inherited);
        boolean nested=false;for(Element child:e.children())if(blockTag(tag(child))){nested=true;break;}
        if(t.equals("title")){
            String title=BookText.clean(e.text());if(!title.isEmpty())out.add(new BookText.Block(title,BookText.Kind.HEADING));return;
        }
        if(!nested){emit(e.childNodes(),out,kind);return;}
        ArrayList<Node> inline=new ArrayList<>();
        for(Node n:e.childNodes()){
            if(n instanceof Element&&blockTag(tag((Element)n))){
                emit(inline,out,kind);inline.clear();walk((Element)n,out,kind);
            }else inline.add(n);
        }
        emit(inline,out,kind);
    }
    private static void emit(List<Node> nodes,List<BookText.Block> out,BookText.Kind kind){
        if(nodes.isEmpty())return;
        StringBuilder text=new StringBuilder();ArrayList<BookText.Mark> marks=new ArrayList<>();
        for(Node n:nodes)append(n,text,marks,0);
        int start=0,end=text.length();while(start<end&&Character.isWhitespace(text.charAt(start)))start++;
        while(end>start&&Character.isWhitespace(text.charAt(end-1)))end--;
        if(start==end)return;
        ArrayList<BookText.Mark> adjusted=new ArrayList<>();
        for(BookText.Mark m:marks){int a=Math.max(start,m.start),b=Math.min(end,m.end);if(a<b)adjusted.add(new BookText.Mark(a-start,b-start,m.style));}
        out.add(new BookText.Block(text.substring(start,end),kind,adjusted));
    }
    private static void append(Node node,StringBuilder out,List<BookText.Mark> marks,int inherited){
        if(node instanceof TextNode){
            String s=((TextNode)node).getWholeText().replace("\u00ad","").replace('\u00a0',' ');
            int start=out.length();
            for(int i=0;i<s.length();i++){
                char c=s.charAt(i);
                if(Character.isWhitespace(c)){
                    if(out.length()>0&&!Character.isWhitespace(out.charAt(out.length()-1)))out.append(' ');
                }else out.append(c);
            }
            if(inherited!=0&&start<out.length())marks.add(new BookText.Mark(start,out.length(),inherited));
        }else if(node instanceof Element){
            Element e=(Element)node;String t=tag(e);if(skip(t))return;
            if(t.equals("br")){out.append('\n');return;}
            int style=inherited;
            if(t.equals("b")||t.equals("strong"))style|=1;
            if(t.equals("i")||t.equals("em")||t.equals("emphasis"))style|=2;
            if(t.equals("u"))style|=4;
            if(t.equals("s")||t.equals("strikethrough")||t.equals("del"))style|=8;
            String css=e.attr("style").toLowerCase(Locale.ROOT).replaceAll("\\s+","");
            if(css.contains("font-weight:bold")||css.matches(".*font-weight:[6-9]00(?:;|$).*"))style|=1;
            if(css.contains("font-style:italic"))style|=2;
            for(Node child:e.childNodes())append(child,out,marks,style);
        }
    }
}
