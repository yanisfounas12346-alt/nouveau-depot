package fr.mangavoice.app;

/** Pixel geometry independent of the screen density. All upper bounds are exclusive. */
final class ZonePlan {
    static final int WIDTH=1440, BAND=1600, OVERLAP=256, LIMIT=300;
    static final long FILE_LIMIT=4L << 20, TOTAL_LIMIT=100L << 20;

    final int image, page, sx, sy, sw, sh, width, height;
    final String digest;
    final int[] box;
    final long bytes;

    ZonePlan(int image, int page, int sx, int sy, int sw, int sh, int width, int height,
             String digest, long bytes, int[] crop) {
        if (image<1 || page<0 || page>300 || sx<0 || sy<0 || sw<32 || sh<32 ||
                (long)sx+sw>100000 || (long)sy+sh>100000 || width<32 || height<32 ||
                width>2600 || height>2600 || (long)width*height>2350000 ||
                bytes<1 || bytes>FILE_LIMIT || !valid(crop,width,height))
            throw new IllegalArgumentException("Zone invalide");
        this.image=image; this.page=page; this.sx=sx; this.sy=sy;
        this.sw=sw; this.sh=sh; this.width=width; this.height=height;
        this.digest=digest; this.bytes=bytes; this.box=crop.clone();
    }

    static boolean valid(int[] box,int w,int h) {
        return box!=null && box.length==4 && box[0]>=0 && box[1]>=0 && box[2]<=w && box[3]<=h
                && (long)box[2]-box[0]>=32 && (long)box[3]-box[1]>=32;
    }

    int x(int i) { return sx + (int)Math.round((double)sw*box[i]/width); }
    int y(int i) { return sy + (int)Math.round((double)sh*box[i]/height); }
    boolean duplicate(ZonePlan other) {
        if (digest.equals(other.digest) && java.util.Arrays.equals(box,other.box)) return true;
        return image==other.image && Math.abs(x(0)-other.x(0))<3 && Math.abs(x(2)-other.x(2))<3
                && Math.abs(y(1)-other.y(1))<3 && Math.abs(y(3)-other.y(3))<3;
    }

    String warningAfter(ZonePlan prev) {
        if (prev==null) return "";
        if (image==prev.image) {
            if (y(1)>prev.y(3)+4) return "Espace non couvert entre les zones.";
            if (y(3)<prev.y(1)-4) return "Retour vers le haut de la page.";
            if (x(0)>prev.x(2)+4 || x(2)<prev.x(0)-4) return "Espace horizontal non couvert.";
            if (y(1)<prev.y(3)-4 && y(3)>prev.y(1)+4 && x(0)<prev.x(2) && x(2)>prev.x(0))
                return "Chevauchement possible entre les zones.";
        } else if (page>0 && prev.page>0 && page!=prev.page+1)
            return "Ordre ou page manquante à vérifier.";
        return "";
    }

    static int sample(int w, int h) {
        if (w<1 || h<1 || w>100000 || h>100000) throw new IllegalArgumentException("Image trop grande");
        int sample=1;
        while (w>WIDTH*sample || h>60000*sample) sample*=2;
        // ML Kit requires both dimensions >= 32. A thin JPEG can stay at native resolution.
        if (w<=2600 && h<=2600 && Math.min(w,h)/sample<32) return 1;
        return sample;
    }
}
