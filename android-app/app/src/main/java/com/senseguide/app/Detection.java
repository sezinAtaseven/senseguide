package com.senseguide.app;

public class Detection {
   private String nesne;
    private int konum;
    private double guven;

    public Detection(String nesne, int konum, double guven) {
        this.nesne = nesne;
        this.konum = konum;
        this.guven = guven;
    }

    public String getNesne(){
        return nesne;
    }

      public int getKonum(){
        return konum;
    }
      public double getGuven(){
        return guven;
    }
}
