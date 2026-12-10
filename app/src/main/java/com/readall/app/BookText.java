package com.readall.app;

import java.util.*;
import java.util.regex.*;

final class BookText {
    enum Kind { PARAGRAPH, CONTINUATION, HEADING, SUBHEADING, QUOTE, VERSE, CENTER, RIGHT, NO_INDENT }
    static final class Mark {
        final int start,end,style;
        Mark(int start,int end,int style){this.start=start;this.end=end;this.style=style;}
    }
    static final class Block {
        final String text;
        final Kind kind;
        final List<Mark> marks;
        Block(String text,Kind kind){this(text,kind,Collections.emptyList());}
        Block(String text,Kind kind,List<Mark> marks){this.text=text;this.kind=kind;this.marks=marks;}
    }
    final String text;
    final List<Block> blocks;
    final int[] offsets;
    BookText(List<Block> input){
        blocks=new ArrayList<>(input);offsets=new int[blocks.size()];
        StringBuilder out=new StringBuilder();
        for(int i=0;i<blocks.size();i++){
            Block b=blocks.get(i);
            if(i>0){
                Kind prev=blocks.get(i-1).kind;
                out.append('\n');
                if(isTitle(b.kind)||isTitle(prev)||b.kind==Kind.QUOTE||prev==Kind.QUOTE)out.append('\n');
            }
            offsets[i]=out.length();out.append(b.text);
        }
        text=out.toString();
    }
    static boolean isTitle(Kind k){return k==Kind.HEADING||k==Kind.SUBHEADING;}
    static String clean(String s){
        return s.replace("\u00ad","").replace('\u00a0',' ').replace('\u202f',' ')
                .replaceAll("[\\t\\x0B\\f ]+"," ").trim();
    }
    private static final Pattern TITLE=Pattern.compile("(?iu)^(?:(?:глава|часть|книга|раздел|chapter|part|book|том|песнь)\\s+(?:[\\p{N}ivxlcdm]+|[\\p{L}]+)(?:[\\s.:—–-].*)?|пролог|эпилог|предисловие|послесловие|введение|оглавление|заключение|prologue|epilogue|preface|contents|[IVXLCDM]{1,8}\\.?|[0-9]{1,3}\\.?)$");
    static boolean heading(String line){
        String s=clean(line);
        if(s.isEmpty()||s.length()>100)return false;
        if(TITLE.matcher(s).matches())return true;
        int letters=0,upper=0;
        for(int i=0;i<s.length();i++){char c=s.charAt(i);if(Character.isLetter(c)){letters++;if(Character.isUpperCase(c))upper++;}}
        return letters>=3&&letters==upper&&s.length()<=80&&!s.endsWith("!")&&!s.endsWith("?")&&!s.endsWith(",");
    }
    private static final Pattern WORD_BREAK=Pattern.compile("(?iu)([\\p{L}]+)([-\\u00ad])\\s*\\n\\s*([\\p{Ll}]+)");
    static String unwrap(String input){
        Matcher m=WORD_BREAK.matcher(input);StringBuffer out=new StringBuffer();
        while(m.find()){
            String a=m.group(1),b=m.group(3),x=a.toLowerCase(Locale.ROOT),y=b.toLowerCase(Locale.ROOT);
            boolean compound=m.group(2).equals("-")&&(Arrays.asList("по","во","в","из","кое","экс","вице","мини","макси","северо","юго","научно").contains(x)
                    ||Arrays.asList("то","либо","нибудь","ка","таки","де","с").contains(y));
            m.appendReplacement(out,Matcher.quoteReplacement(a+(compound?"-":"")+b));
        }
        m.appendTail(out);
        return clean(out.toString().replace('\n',' '));
    }
    static List<Block> plain(String input,boolean pdf){
        String normalized=input.replace("\r\n","\n").replace('\r','\n').replace("\uFEFF","");
        ArrayList<Block> result=new ArrayList<>();
        StringBuilder pending=new StringBuilder();
        String[] lines=normalized.split("\n",-1);
        int longLines=0,shortLines=0;
        for(String line:lines){int n=clean(line).length();if(n>=55)longLines++;else if(n>0&&n<40)shortLines++;}
        boolean wrapped=pdf||longLines>=4&&longLines>shortLines*2;
        for(String line:lines){
            String s=clean(line);
            if(s.isEmpty()){flush(result,pending);continue;}
            if(heading(s)){flush(result,pending);result.add(new Block(s,Kind.HEADING));continue;}
            boolean indent=line.startsWith("\t")||line.startsWith("  ")||line.startsWith("\u2003");
            if(indent||!wrapped)flush(result,pending);
            if(pending.length()>0)pending.append('\n');
            pending.append(line.trim());
        }
        flush(result,pending);return result;
    }
    private static void flush(List<Block> out,StringBuilder pending){
        if(pending.length()==0)return;
        String s=unwrap(pending.toString());if(!s.isEmpty())out.add(new Block(s,Kind.PARAGRAPH));
        pending.setLength(0);
    }
    static List<BookText> paginate(List<Block> blocks){
        ArrayList<BookText> result=new ArrayList<>();
        ArrayList<Block> batch=new ArrayList<>();int size=0;
        for(Block block:blocks){
            if(block.text.isEmpty())continue;
            int pos=0;
            while(pos<block.text.length()){
                int end=Math.min(block.text.length(),pos+8000);
                if(end<block.text.length()){
                    int split=block.text.lastIndexOf(' ',end);
                    if(split>pos+4000)end=split+1;
                    if(Character.isHighSurrogate(block.text.charAt(end-1)))end--;
                }
                if(!batch.isEmpty()&&(size+end-pos>8000||isTitle(block.kind)&&pos==0&&size>3000)){
                    result.add(new BookText(batch));batch.clear();size=0;
                }
                ArrayList<Mark> marks=new ArrayList<>();
                for(Mark mark:block.marks){int l=Math.max(pos,mark.start),r=Math.min(end,mark.end);if(l<r)marks.add(new Mark(l-pos,r-pos,mark.style));}
                Block part=new Block(block.text.substring(pos,end),pos==0?block.kind:Kind.CONTINUATION,marks);
                batch.add(part);size+=part.text.length()+2;pos=end;
            }
        }
        if(!batch.isEmpty())result.add(new BookText(batch));return result;
    }
}
