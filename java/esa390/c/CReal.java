// C90-835.md
package esa390.c;

import java.math.*;
import java.util.Arrays;

/** Short and long IBM hexadecimal floating point in guest byte order. */
final class CReal {
  private CReal() {}

  /** Normalize a finite decimal value and round the stored fraction to nearest even. */
  static byte[] encode(BigDecimal value,int width){
    byte[] out=new byte[width];
    if(value.signum()==0)return out;
    long order=(long)value.precision()-value.scale();
    if(order>77)throw new ArithmeticException("HFP overflow");
    if(order< -80)return out;
    int bits=(width-1)*8;
    BigDecimal v=value.abs(),base=BigDecimal.valueOf(16);
    int exponent=64;
    while(v.compareTo(BigDecimal.ONE)>=0){v=v.divide(base);exponent++;}
    while(v.multiply(base).compareTo(BigDecimal.ONE)<0){v=v.multiply(base);exponent--;}
    if(exponent<0)return out;
    long mantissa=v.multiply(BigDecimal.valueOf(1L<<bits)).setScale(0,RoundingMode.HALF_EVEN).longValueExact();
    if(mantissa==(1L<<bits)){mantissa>>>=4;exponent++;}
    if(exponent>127)throw new ArithmeticException("HFP overflow");
    out[0]=(byte)(exponent|(value.signum()<0?128:0));
    for(int i=width-1;i>0;i--){out[i]=(byte)mantissa;mantissa>>>=8;}
    return out;
  }

  /** Decode the full 24 or 56 fraction bits without a binary64 intermediate. */
  static BigDecimal decode(byte[] bytes){
    int shift=4*((bytes[0]&127)-64)-8*(bytes.length-1);
    BigDecimal scale=new BigDecimal(BigInteger.ONE.shiftLeft(Math.abs(shift)));
    BigDecimal n=new BigDecimal(new BigInteger(bytes[0]<0?-1:1,Arrays.copyOfRange(bytes,1,bytes.length)));
    return shift<0?n.divide(scale):n.multiply(scale);
  }
}
