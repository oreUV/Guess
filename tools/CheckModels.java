package app.waymark;

import java.io.File;
import java.io.FileInputStream;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.concurrent.atomic.AtomicBoolean;
import javax.imageio.ImageIO;

/** Desktop smoke test that exercises all five packaged models with ONNX Runtime Java. */
public class CheckModels {
    private static Frame frame(BufferedImage im) {
        int w=im.getWidth(),h=im.getHeight();
        return new Frame(im.getRGB(0,0,w,h,null,0,w),w,h);
    }
    public static void main(String[] args) throws Exception {
        AtomicBoolean stop=new AtomicBoolean();
        try (Vision vision=new Vision(name->new FileInputStream(new File(args[0],name)))) {
            BufferedImage sign=new BufferedImage(1100,640,BufferedImage.TYPE_INT_RGB);
            Graphics2D canvas=sign.createGraphics();
            canvas.setColor(new Color(14,77,128));
            canvas.fillRect(0,0,1100,640);
            canvas.setFont(new Font("SansSerif",Font.BOLD,90));
            canvas.setColor(Color.WHITE);
            canvas.drawString("EIFFEL TOWER",150,300);
            canvas.dispose();
            Frame f=frame(sign);
            System.out.println("Recognized "+vision.readSigns(f,stop));
            Estimate result=vision.analyze(f,stop);
            System.out.println(result.title+" / "+result.detail);
            if (!result.title.equals("Paris, France") || !result.detail.contains("Eiffel Tower"))
                throw new AssertionError("Sign lookup failed");
            canvas=sign.createGraphics();
            canvas.setColor(new Color(14,77,128));
            canvas.fillRect(0,0,1100,640);
            canvas.setFont(new Font("SansSerif",Font.BOLD,90));
            canvas.setColor(Color.WHITE);
            canvas.drawString("INTERSTATE 95",120,300);
            canvas.dispose();
            f=frame(sign);
            System.out.println("Recognized "+vision.readSigns(f,stop));
            result=vision.analyze(f,stop);
            System.out.println(result.title+" / "+result.detail);
            if (!result.title.equals("United States")) throw new AssertionError("Route sign lookup failed");
            String[][] targets={
                {"MENDOZA","Mendoza, Argentina","Cuyo"},
                {"CANCUN","Cancún, Mexico","Yucatán"},
                {"SURABAYA","Surabaya, Indonesia","Java"},
                {"ИРКУТСК","Irkutsk, Russia","Baikal"},
                {"КАЗАНЬ","Kazan, Russia","Volga"}
            };
            int failures=0;
            for (String[] target:targets) {
                canvas=sign.createGraphics();
                canvas.setColor(new Color(14,77,128));
                canvas.fillRect(0,0,1100,640);
                canvas.setFont(new Font("SansSerif",Font.BOLD,90));
                canvas.setColor(Color.WHITE);
                canvas.drawString(target[0],150,300);
                canvas.dispose();
                f=frame(sign);
                result=vision.analyze(f,stop);
                System.out.println(target[0]+" => "+vision.readSigns(f,stop)+" / "+result.title+" / "+result.detail);
                if (!result.title.equals(target[1]) || !result.detail.contains(target[2])) failures++;
            }
            if (failures>0) throw new AssertionError(failures+" regional checks failed");
            for (int i=1;i<args.length;i++) {
                f=frame(ImageIO.read(new File(args[i])));
                result=vision.analyze(f,stop);
                System.out.println(args[i]+" | "+result.title+" | "+result.detail);
            }
        }
    }
}
