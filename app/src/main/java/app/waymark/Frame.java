package app.waymark;

/** Immutable snapshot of one screen. No location, files or network required. */
final class Frame {
    final int width, height;
    private final int[] rgb;

    Frame(int[] pixels,int w,int h) {
        rgb = pixels;
        width = w;
        height = h;
    }

    static final class Box {
        int left,top,right,bottom;
        Box(int l,int t,int r,int b) { left=l; top=t; right=r; bottom=b; }
        int width() { return right-left; }
        int height() { return bottom-top; }
    }

    Box full() { return new Box(0,0,width,height); }

    // Scale to the training aspect ratio. On tall screens use the central street area.
    Box street() {
        int h = Math.min(height, Math.round(width * .86f));
        int top = (height-h)/2;
        return new Box(0,top,width,top+h);
    }

    Box center() {
        int side=Math.min(width,height);
        int top=(height-side)/2, left=(width-side)/2;
        return new Box(left,top,left+side,top+side);
    }

    private static final float[] CLIP_MEAN = {.48145466f,.4578275f,.40821073f};
    private static final float[] CLIP_SD = {.26862954f,.26130258f,.27577711f};
    private static final float[] MEAN = {.485f,.456f,.406f};
    private static final float[] SD = {.229f,.224f,.225f};

    /** Bilinear resampling with a widened triangle filter for downsampling. */
    float[] tensor(Box area,int w,int h,boolean country,boolean clip) {
        float[] mean=clip?CLIP_MEAN:MEAN,sd=clip?CLIP_SD:SD;
        float[] result = new float[3*w*h];
        float sx = area.width()/(float)w, sy = area.height()/(float)h;
        float rx = Math.max(sx,1f), ry = Math.max(sy,1f);
        for (int y=0; y<h; y++) {
            float cy = area.top+(y+.5f)*sy-.5f;
            int minY = Math.max(area.top,(int)Math.ceil(cy-ry));
            int maxY = Math.min(area.bottom-1,(int)(cy+ry));
            for (int x=0; x<w; x++) {
                float cx = area.left+(x+.5f)*sx-.5f;
                int minX = Math.max(area.left,(int)Math.ceil(cx-rx));
                int maxX = Math.min(area.right-1,(int)(cx+rx));
                float red=0,green=0,blue=0,sum=0;
                for (int j=minY; j<=maxY; j++) {
                    float wy = ry-Math.abs(j-cy);
                    for (int i=minX; i<=maxX; i++) {
                        float weight = wy*(rx-Math.abs(i-cx));
                        int pixel = rgb[j*width+i];
                        red += ((pixel>>16)&255)*weight;
                        green += ((pixel>>8)&255)*weight;
                        blue += (pixel&255)*weight;
                        sum += weight;
                    }
                }
                int k=y*w+x;
                float scale=1f/(255f*sum);
                if (country || clip) {
                    result[k]=(red*scale-mean[0])/sd[0];
                    result[k+w*h]=(green*scale-mean[1])/sd[1];
                    result[k+2*w*h]=(blue*scale-mean[2])/sd[2];
                } else {
                    result[k]=2*blue*scale-1;
                    result[k+w*h]=2*green*scale-1;
                    result[k+2*w*h]=2*red*scale-1;
                }
            }
        }
        return result;
    }
}
