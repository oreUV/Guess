package app.waymark;

import ai.onnxruntime.OnnxTensor;
import ai.onnxruntime.OrtEnvironment;
import ai.onnxruntime.OrtException;
import ai.onnxruntime.OrtSession;
import java.io.*;
import java.nio.FloatBuffer;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import app.waymark.Frame.Box;

/** One serial inference worker owns the sessions and releases them after the last scan. */
final class Vision implements AutoCloseable {
    interface Assets { InputStream open(String name) throws IOException; }

    private final OrtEnvironment env = OrtEnvironment.getEnvironment();
    private final List<OrtSession> models = new ArrayList<>();
    private final OrtSession country, detector, reader, visual, cyrillic;
    private final List<String> labels, alphabet, cyrillicAlphabet;
    private final Gazetteer places;
    private final World world;
    private final Regions regions;
    private final Directions directions;

    Vision(Assets files) throws Exception {
        labels = lines(files,"labels.txt");
        alphabet = lines(files,"characters.txt");
        cyrillicAlphabet = lines(files,"cyrillic.txt");
        regions = new Regions(files);
        directions = new Directions(files,labels);
        places = new Gazetteer(files);
        world = new World(files,labels);
        try (OrtSession.SessionOptions options = new OrtSession.SessionOptions()) {
            options.setIntraOpNumThreads(2);
            options.setInterOpNumThreads(1);
            options.setCPUArenaAllocator(false);
            options.setMemoryPatternOptimization(false);
            country = load(files,"country.onnx",options);
            visual = load(files,"visual.onnx",options);
            detector = load(files,"detector.onnx",options);
            reader = load(files,"latin.onnx",options);
            cyrillic = load(files,"cyrillic.onnx",options);
        } catch (Exception | LinkageError error) {
            close();
            throw error;
        }
    }

    static List<String> lines(Assets files,String name) throws IOException {
        List<String> lines = new ArrayList<>();
        try (BufferedReader in = new BufferedReader(new InputStreamReader(
                files.open(name), StandardCharsets.UTF_8))) {
            String line;
            while ((line=in.readLine())!=null) lines.add(line);
        }
        return lines;
    }

    private OrtSession load(Assets files,String file,OrtSession.SessionOptions options)
            throws IOException,OrtException {
        // APK assets and local test files both report their exact remaining lengths.
        try (DataInputStream in = new DataInputStream(files.open(file))) {
            byte[] model = new byte[in.available()];
            in.readFully(model);
            if (in.read()!=-1) throw new IOException("Unexpected model size");
            OrtSession session = env.createSession(model,options);
            models.add(session);
            return session;
        }
    }

    @Override public void close() {
        for (OrtSession session : models) {
            try { session.close(); } catch (OrtException ignored) {}
        }
        models.clear();
    }

    private float[] run(OrtSession session, Frame image, Box crop, int width, int height)
            throws OrtException {
        float[] data=image.tensor(crop,width,height,session==country,session==visual);
        String input=session.getInputNames().iterator().next();
        try (OnnxTensor tensor = OnnxTensor.createTensor(env,FloatBuffer.wrap(data),
                     new long[]{1,3,height,width});
             OrtSession.Result result = session.run(Collections.singletonMap(input,tensor))) {
            FloatBuffer buffer=((OnnxTensor)result.get(0)).getFloatBuffer();
            float[] out=new float[buffer.remaining()];
            buffer.get(out);
            return out;
        }
    }

    static final class View {
        final float[] scores,wide,center;
        final List<String> signs;
        View(float[] scores,float[] wide,float[] center,List<String> signs) {
            this.scores=scores;
            this.wide=wide;
            this.center=center;
            this.signs=signs;
        }
    }

    static boolean needsRecheck(float[] scores) {
        for (float score:scores) if (score>.95f) return false;
        return true;
    }

    static void blend(float[] scores,float[] inset) {
        for (int i=0;i<scores.length;i++) scores[i]=(scores[i]+inset[i])*.5f;
    }

    View inspect(Frame frame,AtomicBoolean stopped) throws OrtException {
        float[] scores=run(country,frame,frame.street(),384,384);
        // A different aspect ratio and less edge UI. Average probabilities
        // so conflicting predictions lose confidence without a majority vote.
        if (!stopped.get() && needsRecheck(scores))
            blend(scores,run(country,frame,frame.inset(),384,320));
        if (stopped.get()) return null;
        float[] wide=run(visual,frame,frame.street(),224,224);
        float[] center=run(visual,frame,frame.center(),224,224);
        if (stopped.get()) return null;
        return new View(scores,wide,center,readSigns(frame,stopped));
    }

    Estimate analyze(Frame frame,AtomicBoolean stopped) throws OrtException {
        return analyze(frame,stopped,new Round(),false);
    }

    Estimate analyze(Frame frame,AtomicBoolean stopped,Round round,boolean add) throws OrtException {
        return analyzeContent(frame.content(),stopped,round,add);
    }

    Estimate analyzeContent(Frame content,AtomicBoolean stopped,Round round,boolean add) throws OrtException {
        if (content==null) return new Estimate("Waiting for a street view","Show a clear panorama.","");
        View view=inspect(content,stopped);
        if (view==null || stopped.get()) return Estimate.cancelled();
        return resolve(round.accept(view,add));
    }

    /** Aggregate only explicitly linked views. No screenshots are retained. */
    static final class Round {
        private final List<View> views=new ArrayList<>();

        int size() { return views.size(); }

        View accept(View next,boolean add) {
            if (!add || views.size()>=4) views.clear();
            views.add(next);
            if (views.size()==1) return next;
            // Averaging log scores rewards agreement without counting each angle
            // as an independent observation. Floor small probabilities for stability.
            float[] scores=new float[next.scores.length];
            float[] wide=new float[next.wide.length],center=new float[next.center.length];
            LinkedHashSet<String> signs=new LinkedHashSet<>();
            for (View v:views) {
                signs.addAll(v.signs);
                for (int i=0;i<scores.length;i++)
                    scores[i]+=(float)Math.log(Math.max(1e-6f,v.scores[i]))/views.size();
                for (int i=0;i<wide.length;i++) {
                    wide[i]+=v.wide[i]/views.size();
                    center[i]+=v.center[i]/views.size();
                }
            }
            float sum=0;
            for (int i=0;i<scores.length;i++) sum+=(scores[i]=(float)Math.exp(scores[i]));
            for (int i=0;i<scores.length;i++) scores[i]/=sum;
            return new View(scores,wide,center,new ArrayList<>(signs));
        }
    }

    Estimate resolve(View view) {
        float[] similarities=world.similarity(view.wide,view.center);
        World.Guess guess=world.combine(view.scores,similarities,view.signs);
        Estimate result=regions.resolve(places,guess,view.signs,view.wide,view.center);
        if (result.title.equals("Waiting for a street view")) return result;
        // A strong country requires the classifier and the final lookup to agree.
        // Sign overrides and confidence estimates for region or city do not qualify.
        int index=labels.indexOf(guess.country);
        boolean strong=index>=0 && view.scores[index]>=.80f && guess.support>=.7f &&
                (result.title.equals(guess.country) || result.title.endsWith(", "+guess.country));
        // A direction is a second, independent guess. It must never raise the
        // country score, change the title, or override a sign or regional match.
        if (strong) result=directions.scene(result,guess.country,view.wide,view.center);
        if (result.title.equals("United States") && guess.country.equals(result.title)) {
            String code=World.corridor(view.signs);
            if (code!=null) result=Estimate.place(result.title,guess.country,code,"","Interstate route","");
        }
        String detail=result.detail;
        if (detail.endsWith("No clear city sign")) detail="No clear city sign";
        if (detail.startsWith("Tentative guess  ·  ")) detail=detail.substring("Tentative guess  ·  ".length());
        if (result.title.equals(guess.country) && guess.support<.25f)
            return new Estimate(result.title,"Weak match  ·  Try Add view or zoom in on a sign","");
        String prefix=strong?"Strong country match":"Tentative";
        return new Estimate(result.title,prefix+"  ·  "+detail,result.speech,strong);
    }

    List<String> readSigns(Frame frame,AtomicBoolean stopped) throws OrtException {
        float scale = Math.min(1f,832f/Math.max(frame.width,frame.height));
        int w = Math.max(32,32*Math.round(frame.width*scale/32));
        int h = Math.max(32,32*Math.round(frame.height*scale/32));
        float[] mask = run(detector,frame,frame.full(),w,h);
        List<Box> boxes=regions(mask,w,h,frame.width,frame.height);
        List<String> signs=new ArrayList<>();
        int tried=0;
        for (Box box:boxes) {
            if (stopped.get() || tried++>=10) break;
            int width=Math.max(48,Math.min(512,Math.round(48f*box.width()/box.height())));
            float[] text=run(reader,frame,box,width,48);
            Reading best=decode(text,alphabet);
            // Try Cyrillic on the largest signs and uncertain Latin reads only.
            if (tried<=3 || (tried<=6 && best.confidence<.84f)) {
                Reading other=decode(run(cyrillic,frame,box,width,48),cyrillicAlphabet);
                // An exact dictionary hit can disambiguate a convincing Latin lookalike.
                if (other.confidence>=.65f && other.text.matches("[\u0400-\u04ff]{5,}") &&
                        regions.sign("Russia",Collections.singletonList(other.text))!=null) {
                    signs.add(other.text);
                    continue;
                }
                if (other.text.matches(".*[\u0400-\u04ff]{3,}.*") &&
                        other.confidence>.84f && other.confidence>best.confidence+.015f) best=other;
            }
            if (best.text.length()>=3 && best.confidence>=.78f) signs.add(best.text);
        }
        return signs;
    }

    // CTC decoding. Index zero is blank. Repeated letters require an intervening blank.
    private static final class Reading {
        final String text;
        final float confidence;
        Reading(String text,float confidence) { this.text=text; this.confidence=confidence; }
    }

    private Reading decode(float[] scores,List<String> alphabet) {
        int count=alphabet.size()+1;
        if (scores.length%count!=0) throw new IllegalStateException("Wrong alphabet");
        StringBuilder output=new StringBuilder();
        int previous=0,letters=0;
        float confidence=0;
        for (int i=0;i<scores.length;i+=count) {
            int best=0;
            for (int j=1;j<count;j++) if (scores[i+j]>scores[i+best]) best=j;
            if (best!=0 && best!=previous) {
                output.append(alphabet.get(best-1));
                confidence+=scores[i+best];
                letters++;
            }
            previous=best;
        }
        return new Reading(output.toString().trim(),letters>0 ? confidence/letters : 0f);
    }

    // Connected components of the detector heat map, expanded to include letter edges.
    private static List<Box> regions(float[] mask,int w,int h,int originalW,int originalH) {
        List<Box> boxes=new ArrayList<>();
        int[] queue=new int[mask.length];
        for (int start=0;start<mask.length;start++) {
            if (mask[start]<.33f) continue;
            int l=w,t=h,r=0,b=0,tail=1;
            queue[0]=start;
            float sum=mask[start];
            mask[start]=0;
            for (int head=0;head<tail;head++) {
                int p=queue[head],x=p%w,y=p/w;
                l=Math.min(l,x); t=Math.min(t,y);
                r=Math.max(r,x+1); b=Math.max(b,y+1);
                for (int j=Math.max(0,y-1);j<=Math.min(h-1,y+1);j++) {
                    for (int i=Math.max(0,x-1);i<=Math.min(w-1,x+1);i++) {
                        int n=j*w+i;
                        if (mask[n]>=.33f) {
                            sum+=mask[n];
                            mask[n]=0;
                            queue[tail++]=n;
                        }
                    }
                }
            }
            if (tail<20 || sum/tail<.55f || b-t<3 || r-l<1.3f*(b-t)) continue;
            if (t<h*.045f || b>h*.95f) continue;
            int pad=Math.max(2,Math.round(.72f*(b-t)*(r-l)/(b-t+r-l)));
            boxes.add(new Box(Math.max(0,l-pad)*originalW/w,Math.max(0,t-pad)*originalH/h,
                    Math.min(w,r+pad)*originalW/w,Math.min(h,b+pad)*originalH/h));
        }
        boxes.sort((a,b) -> Integer.compare(b.width()*b.height(),a.width()*a.height()));
        return boxes;
    }
}
