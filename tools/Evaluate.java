package app.waymark;

import java.io.*;
import java.awt.image.BufferedImage;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import javax.imageio.ImageIO;

/** Offline desktop evaluation on a TSV of country followed by 1–4 image paths.
 * The label is used only after inference. Unanswered rows are counted as misses.
 */
public final class Evaluate {
    private static final class Counts {
        int total,correct,spoken,spokenCorrect;
        void score(Estimate guess,String expected) {
            boolean hit=guess.title.equals(expected) || guess.title.endsWith(", "+expected);
            total++;
            if (hit) correct++;
            if (!guess.announcement(true).isEmpty()) {
                spoken++;
                if (hit) spokenCorrect++;
            }
        }

        void print(int views) {
            if (total==0) return;
            System.out.printf(Locale.US,"%d view(s) | all %d/%d | strong %d/%d | coverage %.1f%%%n",
                    views,correct,total,spokenCorrect,spoken,100.0*spoken/total);
        }
    }

    public static void main(String[] args) throws Exception {
        if (args.length<2 || args.length>3)
            throw new IllegalArgumentException("Expected assets, manifest.tsv and optional predictions.tsv");
        Counts[] counts={new Counts(),new Counts(),new Counts(),new Counts()};
        AtomicBoolean stop=new AtomicBoolean();
        try (BufferedWriter predictions=args.length==3 ? new BufferedWriter(new OutputStreamWriter(
                     new FileOutputStream(args[2]),StandardCharsets.UTF_8)) : null;
             Vision v=new Vision(n->new FileInputStream(new File(args[0],n)));
             BufferedReader in=new BufferedReader(new InputStreamReader(
                     new FileInputStream(args[1]),StandardCharsets.UTF_8))) {
            String line;
            while ((line=in.readLine())!=null) {
                String[] row=line.split("\t",-1);
                if (row.length<2 || row.length>5) throw new IOException("Invalid manifest row");
                Vision.Round round=new Vision.Round();
                for(int i=1;i<row.length;i++) {
                    BufferedImage im=ImageIO.read(new File(row[i]));
                    int w=im.getWidth(),h=im.getHeight();
                    Frame frame=new Frame(im.getRGB(0,0,w,h,null,0,w),w,h);
                    Estimate result=v.analyze(frame,stop,round,i>1);
                    counts[i-1].score(result,row[0]);
                    if (predictions!=null) {
                        predictions.write(row[0]+"\t"+result.strong+"\t"+result.title+"\t"+result.speech);
                        predictions.newLine();
                    }
                }
            }
        }
        for(int i=0;i<counts.length;i++) counts[i].print(i+1);
    }
}
