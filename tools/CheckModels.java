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
            if (!result.speech.contains("northern France") || !result.title.equals("Paris, France") || !result.detail.contains("Eiffel Tower"))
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
            if (!result.title.equals("United States") || !result.speech.contains("eastern United States")) throw new AssertionError("Route sign lookup failed");
            String[][] targets={
                {"MARSEILLE","Marseille, France","southern France","southern France"},
                {"MENDOZA","Mendoza, Argentina","Cuyo","western Argentina"},
                {"CANCUN","Cancún, Mexico","Yucatán","eastern Mexico"},
                {"SURABAYA","Surabaya, Indonesia","Java","southern Indonesia"},
                {"ИРКУТСК","Irkutsk, Russia","Baikal","southeastern Russia"},
                {"КАЗАНЬ","Kazan, Russia","Tatarstan","western Russia"},
                {"TORONTO","Toronto, Canada","Ontario","southeastern Canada"},
                {"BENGALURU","Bengaluru, India","Karnataka","southern India"},
                {"SEATTLE","Seattle, United States","Washington","northwestern United States"},
                {"TEXAS","Texas, United States","Texas","southern United States"}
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
                System.out.println("Speech: "+result.speech);
                if (!result.speech.contains(target[3]) || !result.title.equals(target[1]) || !result.detail.contains(target[2])) failures++;
            }
            if (failures>0) throw new AssertionError(failures+" regional checks failed");
            // Match a photo near the top of a portrait viewer to the same
            // photo without bars. Only feed RGB pixels to the engine.
            for (int i=1;i<args.length;i++) {
                BufferedImage street=ImageIO.read(new File(args[i]));
                f=frame(street);
                result=vision.analyze(f,stop);
                System.out.println(args[i]+" | "+result.title+" | "+result.detail);
                if (street.getWidth()>street.getHeight()) {
                    BufferedImage phone=new BufferedImage(street.getWidth()+16,street.getWidth()*2,
                            BufferedImage.TYPE_INT_RGB);
                    Graphics2D g=phone.createGraphics();
                    g.drawImage(street,8,32,null);
                    g.dispose();
                    Estimate fromPhone=vision.analyze(frame(phone),stop);
                    if (!fromPhone.title.equals(result.title) || !fromPhone.speech.equals(result.speech))
                        throw new AssertionError("Portrait padding changed "+args[i]);
                    System.out.println("Portrait view matched");
                }
            }
        }
    }
}
