package app.waymark;

import java.awt.image.BufferedImage;
import java.io.File;
import java.io.FileInputStream;
import java.util.Arrays;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;
import javax.imageio.ImageIO;

/** Desktop benchmark. Decoding, capture scheduling, UI and speech are excluded. */
public class Benchmark {
    public static void main(String[] args) throws Exception {
        if (args.length<3) throw new IllegalArgumentException("Supply assets, one cold image, then warm images");
        Locale.setDefault(Locale.US);
        double[] warm=new double[args.length-2];
        AtomicBoolean stopped=new AtomicBoolean();
        long start=System.nanoTime();
        try (Vision vision=new Vision(name->new FileInputStream(new File(args[0],name)))) {
            System.out.printf("Load %.3f s%n",(System.nanoTime()-start)*1e-9);
            for(int i=1;i<args.length;i++) {
                BufferedImage image=ImageIO.read(new File(args[i]));
                int w=image.getWidth(),h=image.getHeight();
                Frame frame=new Frame(image.getRGB(0,0,w,h,null,0,w),w,h);
                start=System.nanoTime();
                Estimate guess=vision.analyze(frame,stopped);
                double elapsed=(System.nanoTime()-start)*1e-9;
                if(i>1) warm[i-2]=elapsed;
                System.out.printf("%s %dx%d %.3f s %s %s%n",i==1?"First":"Warm",w,h,elapsed,guess.title,guess.detail);
            }
        }
        Arrays.sort(warm);
        int n=warm.length;
        System.out.printf("Warm n=%d min=%.3f median=%.3f p90=%.3f max=%.3f seconds%n",
                n,warm[0],(warm[(n-1)/2]+warm[n/2])/2,warm[(int)Math.ceil(n*.9)-1],warm[n-1]);
    }
}
