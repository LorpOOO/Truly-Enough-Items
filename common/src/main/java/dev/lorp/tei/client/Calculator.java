package dev.lorp.tei.client;

import java.util.Locale;
import org.jetbrains.annotations.Nullable;

public final class Calculator {
   private final String s;
   private int pos;

   private Calculator(String s) {
      this.s = s;
   }

   @Nullable
   public static String evaluate(String text) {
      String t = text.trim();
      if (!t.isEmpty() && t.length() <= 200) {
         boolean operator = false;
         boolean digit = false;

         for (int i = 0; i < t.length(); i++) {
            char c = t.charAt(i);
            if (Character.isDigit(c)) {
               digit = true;
            } else if ("+-*/^%".indexOf(c) >= 0) {
               if (c != '-' || i != 0) {
                  operator = true;
               }
            } else if (c != 'x' && c != 215 && c != 247) {
               if (c != '.' && c != ',' && c != '(' && c != ')' && c != ' ') {
                  return null;
               }
            } else {
               operator = true;
            }
         }

         if (digit && operator) {
            try {
               Calculator calc = new Calculator(t.replace(',', '.').replace('×', '*').replace('x', '*').replace('÷', '/'));
               double v = calc.expression();
               calc.skip();
               return calc.pos == calc.s.length() && !Double.isNaN(v) ? format(v) : null;
            } catch (RuntimeException var7) {
               return null;
            }
         } else {
            return null;
         }
      } else {
         return null;
      }
   }

   private static String format(double v) {
      if (Double.isInfinite(v)) {
         return v > 0.0 ? "∞" : "-∞";
      } else if (v == Math.rint(v) && Math.abs(v) < 1.0E15) {
         return Long.toString((long)v);
      } else {
         String r = String.format(Locale.ROOT, "%.10f", v);
         r = r.replaceAll("0+$", "");
         if (r.endsWith(".")) {
            r = r.substring(0, r.length() - 1);
         }

         return r;
      }
   }

   private void skip() {
      while (this.pos < this.s.length() && this.s.charAt(this.pos) == ' ') {
         this.pos++;
      }
   }

   private boolean eat(char c) {
      this.skip();
      if (this.pos < this.s.length() && this.s.charAt(this.pos) == c) {
         this.pos++;
         return true;
      } else {
         return false;
      }
   }

   private double expression() {
      double v = this.term();

      while (true) {
         while (!this.eat('+')) {
            if (!this.eat('-')) {
               return v;
            }

            v -= this.term();
         }

         v += this.term();
      }
   }

   private double term() {
      double v = this.factor();

      while (true) {
         while (!this.eat('*')) {
            if (this.eat('/')) {
               v /= this.factor();
            } else {
               if (!this.eat('%')) {
                  return v;
               }

               v %= this.factor();
            }
         }

         v *= this.factor();
      }
   }

   private double factor() {
      double base = this.unary();
      return this.eat('^') ? Math.pow(base, this.factor()) : base;
   }

   private double unary() {
      if (this.eat('+')) {
         return this.unary();
      } else {
         return this.eat('-') ? -this.unary() : this.primary();
      }
   }

   private double primary() {
      if (this.eat('(')) {
         double v = this.expression();
         if (!this.eat(')')) {
            throw new IllegalStateException("missing )");
         } else {
            return v;
         }
      } else {
         this.skip();
         int start = this.pos;

         while (this.pos < this.s.length() && (Character.isDigit(this.s.charAt(this.pos)) || this.s.charAt(this.pos) == '.')) {
            this.pos++;
         }

         if (start == this.pos) {
            throw new IllegalStateException("number expected");
         } else {
            return Double.parseDouble(this.s.substring(start, this.pos));
         }
      }
   }
}
