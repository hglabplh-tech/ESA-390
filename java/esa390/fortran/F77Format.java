// FORTRAN.md — guest FORTRAN runtime and record format.
package esa390.fortran;

import java.util.*;
import java.util.regex.*;
import static java.lang.Math.*;

/** Parses ANSI F77 edit descriptors independently of the expression lexer. */
final class F77Format {
  /** An expanded format operation.
   * @param kind kind for Edit
   * @param width field width
   * @param digits digits for Edit
   * @param exponent exponent for Edit
   * @param text input text
   */
  record Edit(String kind, int width, int digits, int exponent, String text) {
    /** Initialize variables from a DATA statement.
     * @return whether the condition holds
     */
    boolean data() { return "A I F E D G L".contains(kind) && kind.length()==1; }
  }
  /** Edits for F77Format. */
  final List<Edit> edits = new ArrayList<>();
  /** Current record or edit index. */
  int reversion, at;
  /** Source for F77Format. */
  final String source;
  /** Initialize the F77Format instance from its supplied state.
   * @param source guest source text
   */
  F77Format(String source) {
    this.source=source;
    space(); require('(');
    group(0);
    space();
    Fortran77.check(at==source.length() && !edits.isEmpty(),"Invalid FORMAT");
  }
  /** Skip whitespace in the format specification. */
  void space() { while(at<source.length() && Character.isWhitespace(source.charAt(at))) at++; }
  /** Inspect the current token without consuming it.
   * @return result of peek
   */
  char peek() { space(); return at<source.length()?Character.toUpperCase(source.charAt(at)):'\0'; }
  /** Consume a matching token if present.
   * @param c c for eat
   * @return whether the condition holds
   */
  boolean eat(char c) { if(peek()!=c) return false; at++; return true; }
  /** Require the next format delimiter.
   * @param c c for require
   */
  void require(char c) { Fortran77.check(eat(c),"Expected "+c+" in FORMAT"); }
  /** Recognize or consume a numeric token.
   * @param fallback fallback for number
   * @return computed integer or guest status
   */
  int number(int fallback) {
    space(); int start=at;
    while(at<source.length() && Character.isDigit(source.charAt(at))) at++;
    if(start==at)return fallback;
    int n=Integer.parseInt(source.substring(start,at));
    Fortran77.check(n<=65535,"FORMAT number too large");
    return n;
  }
  /** Append expanded edit descriptors.
   * @param e e for append
   * @param n count or position
   */
  void append(Edit e,int n) {
    Fortran77.check(n>=1 && edits.size()+n<=8192,"FORMAT expansion limit");
    for(int i=0;i<n;i++)edits.add(e);
  }
  /** Read a nested format group.
   * @param depth depth for group
   */
  void group(int depth) {
    Fortran77.check(depth<=64,"FORMAT nesting limit");
    while(!eat(')')) {
      Fortran77.check(peek()!='\0',"Unclosed FORMAT");
      if(eat(','))continue;
      int sign=eat('-')?-1:eat('+')?1:0;
      int n=number(-1);
      char c=peek();
      Fortran77.check(sign==0 || c=='P' && n>=0,"Invalid scale factor");
      if(c=='(') {
        at++; int start=edits.size();
        if(depth==0)reversion=start;
        group(depth+1);
        List<Edit> copy=List.copyOf(edits.subList(start,edits.size()));
        Fortran77.check(!copy.isEmpty() && n!=0 && (long)edits.size()+max(0,n-1)*(long)copy.size()<=8192,"FORMAT expansion limit");
        for(int i=1;i<n;i++)edits.addAll(copy);
      } else if(c=='\'' || c=='"') {
        at++; StringBuilder b=new StringBuilder(); boolean end=false;
        while(at<source.length()) {
          char ch=source.charAt(at++);
          if(ch==c) {
            if(at<source.length() && source.charAt(at)==c){at++;b.append(c);}
            else {end=true;break;}
          } else b.append(ch);
        }
        Fortran77.check(end,"Unclosed FORMAT literal");
        append(new Edit("TEXT",0,0,0,b.toString()),n<0?1:n);
      } else {
        at++;
        if(c=='H') {
          Fortran77.check(n>=1 && at+n<=source.length(),"Invalid Hollerith length");
          append(new Edit("TEXT",0,0,0,source.substring(at,at+n)),1); at+=n;
        } else if(c=='P') {
          Fortran77.check(n>=0 && n<=128,"Invalid scale factor");
          append(new Edit("P",sign<0?-n:n,0,0,""),1);
        } else if(c=='X') append(new Edit("X",n<0?1:n,0,0,""),1);
        else if(c=='/' || c==':') append(new Edit(String.valueOf(c),0,0,0,""),n<0?1:n);
        else if(c=='T') {
          Fortran77.check(n<0,"T descriptor has no repetition factor");
          String kind=eat('L')?"TL":eat('R')?"TR":"T";
          int count=number(-1); Fortran77.check(count>=1,"Missing tab position");
          append(new Edit(kind,count,0,0,""),1);
        } else if(c=='S' || c=='B') {
          String kind=c=='S'?(eat('P')?"SP":eat('S')?"SS":"S"):(eat('N')?"BN":eat('Z')?"BZ":"");
          Fortran77.check(!kind.isEmpty() && n<0,"Invalid sign or blank control");
          append(new Edit(kind,0,0,0,""),1);
        } else {
          Fortran77.check("AIFEDGL".indexOf(c)>=0,"Unknown FORMAT descriptor "+c);
          int w=number(c=='A'?0:-1), d=-1, ex=0;
          if(eat('.')) d=number(-1);
          if((c=='E'||c=='G') && eat('E')) ex=number(-1);
          Fortran77.check(w>=0 && w<=4096 && (w>0||c=='A') && d<=128 && ex>=0 && ex<=16,
              "Invalid field width/precision");
          Fortran77.check("FEDG".indexOf(c)<0 || d>=0,"Missing decimal precision");
          Fortran77.check("AL".indexOf(c)<0 || d<0,"Unexpected precision");
          append(new Edit(String.valueOf(c),w,d,ex,""),n<0?1:n);
        }
      }
    }
  }

  /** Fortran field rendering, with sign and scale control.
   * @param e e for output
   * @param value value for output
   * @param scale scale for output
   * @param plus plus for output
   * @return resulting text
   */
  static String output(Edit e,Object value,int scale,boolean plus) {
    String k=e.kind(), s; int w=e.width(), d=max(0,e.digits());
    String sign="";
    if(k.equals("A")) {
      Fortran77.check(value instanceof String,"A requires character data");
      s=(String)value;
      if(w>0 && s.length()>w)return s.substring(0,w);
    } else if(k.equals("L")) {
      Fortran77.check(value instanceof Boolean,"L requires logical data");
      s=(Boolean)value?"T":"F";
    } else if(k.equals("I")) {
      Fortran77.check(value instanceof Integer,"I requires integer data");
      long i=Fortran77.integer(value);
      sign=i<0?"-":plus?"+":"";
      s=Long.toString(abs(i));
      if(i==0 && e.digits()==0) {s="";sign="";}
      s=sign+"0".repeat(max(0,d-s.length()))+s;
    } else {
      Fortran77.check(value instanceof Number,"Numeric FORMAT item required");
      double v=Fortran77.num(value), a=abs(v);
      sign=Double.doubleToRawLongBits(v)<0?"-":plus?"+":"";
      if(!Double.isFinite(a))s=sign+Double.toString(a);
      else if(k.equals("F"))s=sign+fixed(a*pow(10,scale),d);
      else if(k.equals("G") && (a==0 || a>=0.1 && a<pow(10,d))) {
        int dec=a==0?max(0,d-1):max(0,d-1-(int)floor(log10(a)));
        int reserve=(e.exponent()==0?2:e.exponent())+2;
        String t=sign+fixed(a,dec);
        if(t.length()>w-reserve)return "*".repeat(w);
        s=" ".repeat(w-reserve-t.length())+t+" ".repeat(reserve);
      } else {
        int exp=a==0?0:(int)floor(log10(a))+1-scale;
        double mant=a==0?0:a/pow(10,exp);
        int precision=max(0,d-max(0,scale-1));
        String t=fixed(mant,precision);
        if(a!=0 && Double.parseDouble(t)>=pow(10,scale)) {
          exp++; t=fixed(mant/10,precision);
        }
        int ew=e.exponent()==0?2:e.exponent();
        String et=Integer.toString(abs(exp));
        boolean omit=e.exponent()==0 && et.length()==3;
        if(!omit && et.length()>ew)return "*".repeat(w);
        s=sign+t+(omit?"":k.equals("D")?"D":"E")+(exp<0?"-":"+")+"0".repeat(max(0,ew-et.length()))+et;
      }
    }
    if(w==0)return s;
    if(s.length()>w && s.matches("[+-]?0\\..*"))s=s.replaceFirst("^(\\+|-)?0\\.","$1.");
    return s.length()>w?"*".repeat(w):" ".repeat(w-s.length())+s;
  }
  /** Preserve the decimal point even when d is zero.
   * @param a first operand
   * @param d d for fixed
   * @return resulting text
   */
  static String fixed(double a,int d) {
    String s=String.format(Locale.ROOT,"%."+d+"f",a);
    return d==0?s+".":s;
  }
  /** Decode a numeric input field (implied decimal, blank control and scale).
   * @param e e for input
   * @param raw raw for input
   * @param type type for input
   * @param length extent in bytes
   * @param scale scale for input
   * @param zeroBlank zero blank for input
   * @return result of input
   */
  static Object input(Edit e,String raw,String type,int length,int scale,boolean zeroBlank) {
    String k=e.kind();
    if(k.equals("A")) {
      Fortran77.check(type.equals("CHARACTER"),"A requires character data");
      return raw.length()>length?raw.substring(raw.length()-length):raw;
    }
    if(k.equals("L")) {
      Fortran77.check(type.equals("LOGICAL"),"L requires logical data");
      String v=raw.trim().toUpperCase(Locale.ROOT).replaceFirst("^\\.","");
      Fortran77.check(v.startsWith("T")||v.startsWith("F"),"Invalid logical field");
      return v.startsWith("T");
    }
    String s=raw.stripLeading();
    s=zeroBlank?s.replace(' ','0'):s.replace(" ","");
    if(s.isEmpty())s="0";
    if(k.equals("I")) {
      Fortran77.check(type.equals("INTEGER"),"I requires integer data");
      return Integer.valueOf(s);
    }
    Fortran77.check(!type.equals("CHARACTER")&&!type.equals("LOGICAL")&&!type.equals("INTEGER"),"Real descriptor requires real data");
    s=s.toUpperCase(Locale.ROOT).replace('D','E');
    if(!s.contains("E"))s=s.replaceFirst("(?<=\\d)([+-]\\d+)$","E$1");
    double v=Double.parseDouble(s);
    if(!s.contains("."))v/=pow(10,max(0,e.digits()));
    if(!s.contains("E"))v/=pow(10,scale);
    return v;
  }
}
