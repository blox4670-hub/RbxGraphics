import java.awt.*;
import java.awt.image.BufferedImage;
import java.nio.file.*;
import javax.imageio.ImageIO;

/** Compile the original artwork at Android launcher densities without redrawing it. */
class LauncherIcons {
    static final Path RES=Path.of("app/src/main/res");

    static void write(BufferedImage source, String density, int size, int side, String name) throws Exception {
        int margin=(size-side)/2;
        double radius=size*(name.equals("ic_launcher") ? 0.5 : 33.0/108);
        if (Math.hypot(size/2.0-margin, size/2.0-margin)>radius)
            throw new IllegalArgumentException("Outside mask: "+density);
        BufferedImage bitmap=new BufferedImage(size,size,BufferedImage.TYPE_INT_ARGB);
        Graphics2D g=bitmap.createGraphics();
        if (name.equals("ic_launcher")) {
            g.setColor(new Color(source.getRGB(source.getWidth()-1,0)));
            g.fillRect(0,0,size,size);
        }
        g.drawImage(source.getScaledInstance(side,side,Image.SCALE_AREA_AVERAGING),margin,margin,null);
        g.dispose();
        Path folder=Files.createDirectories(RES.resolve("mipmap-"+density));
        ImageIO.write(bitmap,"png",folder.resolve(name+".png").toFile());
    }

    public static void main(String[] args) throws Exception {
        BufferedImage source=ImageIO.read(Path.of("artwork","logo-alpha.png").toFile());
        if(source.getWidth()!=source.getHeight()) throw new IllegalArgumentException("Square logo required");
        String[] names={"mdpi","hdpi","xhdpi","xxhdpi","xxxhdpi"};
        int[] scale={2,3,4,6,8};
        for(int i=0;i<names.length;i++){
            int n=scale[i];
            write(source,names[i],24*n,16*n,"ic_launcher");
            write(source,names[i],54*n,(23*n)&~1,"ic_launcher_foreground");
        }
        String navy=String.format("#%06X",source.getRGB(source.getWidth()-1,0)&0xFFFFFF);
        Files.writeString(RES.resolve("values/launcher.xml"),
            "<resources>\n    <color name=\"launcher_background\">"+navy+"</color>\n</resources>\n");
    }
}
