package org.duckcatmine.apocalypse.scenario.city;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

/** Export the deterministic regional layer without loading a world. One pixel per eight blocks. */
public final class ValleyAtlas {
    public static void main(String[] args) throws Exception {
        int half=Valley.HALF, step=8, side=half*2/step;
        var image=new BufferedImage(side,side,BufferedImage.TYPE_INT_RGB);
        var city=CityLayout.of(4242,true,true,3);
        var plan=ValleyRoads.PLAN;
        for(var s:Valley.STOPS) System.out.printf("      {name:'%s', x:%d, z:%d, district:'%s'},%n",s.name(),s.x(),s.z(),city.district(s.x(),s.z()));
        int urban=0;
        for(int j=0;j<side;j++) {
            int prev=80;
            for(int i=0;i<side;i++) {
                int x=i*step-half,z=j*step-half;
                boolean core=Estuary.radius(x,z)<=Valley.JOIN;
                int h=core?city.terrain().height(x,z):Valley.relief(x,z);
                double density=core?1:Valley.density(x,z);
                if(density>.35 && h>=62) urban++;
                int base=h<62?(h<49?0x0b253e:0x154761):h<65&&!core?0x978366:
                        core?0x454954:Valley.snow(x,z)?0x819cae:Valley.dry(x,z)?0x93603f:
                        density>.35?0x3e554d:0x1a4036;
                int light=Math.clamp((h-prev)*6,-26,26)+(h-80)/8;
                prev=h;
                int rgb=0;
                for(int shift=0;shift<=16;shift+=8)
                    rgb |= Math.clamp(((base>>shift)&255)+light,0,255)<<shift;
                image.setRGB(i,j,rgb);
            }
        }
        var g=image.createGraphics();
        g.setColor(new Color(0x9d8b72));
        for(var s:plan.sites.all) {
            int r=s.radius();
            g.fillRect((s.x()+half-r)/step,(s.z()+half-r)/step,2*r/step,2*r/step);
        }
        for(int z=-Valley.JOIN;z<=Valley.JOIN;z++) for(int x=-Valley.JOIN;x<=Valley.JOIN;x++)
            if(city.roadway(x,z)) image.setRGB((x+half)/step,(z+half)/step,0xacc2c1);
        for(var l:plan.links) for(int a=l.start();a<=l.end();a++)
            image.setRGB((l.x(a)+half)/step,(l.z(a)+half)/step,0xf5d9a1);
        g.dispose();
        System.out.println("Dense dry area km2 "+urban*step*step/1e6);
        ImageIO.write(image,"png",new File(args[0]));
    }
}
