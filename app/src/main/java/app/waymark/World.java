package app.waymark;

import java.io.*;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Combines country scores, a broader visual vocabulary and independent sign evidence.
 * The weights below are relative votes, not calibrated probabilities. */
final class World {
    private static final int DIM=512;
    private final List<String> names=new ArrayList<>();
    private final Map<String,Integer> codes=new HashMap<>(), domains=new HashMap<>();
    private final Map<String,List<Integer>> prefixes=new HashMap<>();
    private final List<Rule> signs=new ArrayList<>(), clues=new ArrayList<>();
    private final int[] specialists;
    private final float[][] vectors;
    private static final Pattern DOMAIN=Pattern.compile("(?i)\\b[a-z0-9-]{2,}\\.([a-z]{2})(?![a-z0-9.])");
    private static final Pattern PHONE=Pattern.compile("(?<!\\d)\\+\\s*((?:\\d[ ()-]*){7,15})");
    private static final Pattern INTERSTATE=Pattern.compile("(?i)\\b(?:interstate|i[- ])\\s*\\d{1,3}\\b");
    private static final Pattern BR_HIGHWAY=Pattern.compile("(?i)\\bBR[- ]?\\d{3}\\b");
    private static final Pattern NZ_ROUTE=Pattern.compile("(?i)\\b(?:state highway|SH) *\\d{1,3}\\b");

    private final class Rule {
        final String group,label;
        final int[] candidates;
        Rule(String group,String label,String countries) throws IOException {
            this.group=group;
            this.label=label;
            String[] list=countries.isEmpty()?new String[0]:countries.split(" ");
            candidates=new int[list.length];
            for (int i=0;i<list.length;i++) {
                if (!codes.containsKey(list[i])) throw new IOException("Unknown code "+list[i]);
                candidates[i]=codes.get(list[i]);
            }
        }
    }

    World(Vision.Assets assets,List<String> labels) throws IOException {
        for (String line:Vision.lines(assets,"world.tsv")) {
            String[] f=line.split("\t",-1);
            int id=names.size();
            codes.put(f[0],id);
            names.add(f[1].trim());
            if (f[3].length()==3) domains.put(f[3].substring(1),id);
            if (f[4].matches("[0-9]{1,3}"))
                prefixes.computeIfAbsent(f[4],k->new ArrayList<>()).add(id);
        }
        specialists=new int[labels.size()];
        for (int i=0;i<labels.size();i++) {
            specialists[i]=names.indexOf(labels.get(i));
            if (specialists[i]<0) throw new IOException("Missing country "+labels.get(i));
        }
        for (String line:Vision.lines(assets,"signs.tsv")) {
            String[] f=line.split("\\|");
            for (int i=1;i<f.length;i++) signs.add(new Rule("sign",f[i],f[0]));
        }
        for (String line:Vision.lines(assets,"visual-clues.tsv")) {
            String[] f=line.split("\\|");
            clues.add(new Rule(f[0],f[1],f.length>3?f[3]:""));
        }
        vectors=new float[names.size()+clues.size()][DIM];
        try (DataInputStream in=new DataInputStream(new BufferedInputStream(assets.open("vectors.bin")))) {
            for (float[] vector:vectors) for (int i=0;i<DIM;i++) vector[i]=in.readFloat();
            if (in.read()!=-1) throw new IOException("Visual vocabulary mismatch");
        }
    }

    float[] similarity(float[] wide,float[] center) {
        float[] scores=new float[vectors.length];
        // TinyCLIP returns unit vectors. Averaging the two views reduces edge and UI bias.
        for (int i=0;i<vectors.length;i++) {
            float dot=0;
            for (int j=0;j<DIM;j++) dot+=vectors[i][j]*(wide[j]+center[j]);
            scores[i]=dot*.5f;
        }
        return scores;
    }

    private final class Evidence {
        final float[] text=new float[names.size()], context=new float[names.size()];
        final String[] sign=new String[names.size()], feature=new String[names.size()];
        void add(int country,float amount,String hint) {
            // Cropped, duplicated and bilingual signs must not multiply their influence.
            if (amount>text[country]) {
                text[country]=amount;
                sign[country]=hint;
            }
        }
        void read(String raw) {
            String lower=raw.toLowerCase(Locale.ROOT);
            Matcher matcher=DOMAIN.matcher(lower);
            while (matcher.find()) {
                String suffix=matcher.group(1);
                Integer id=domains.get(suffix);
                if (id!=null && !"ai io me tv co ly to cc".contains(suffix))
                    add(id,3.8f,"."+suffix+" domain");
            }
            matcher=PHONE.matcher(raw);
            while (matcher.find()) {
                String number=matcher.group(1).replaceAll("[^0-9]","");
                for (int len=3;len>=1;len--) {
                    String prefix=number.substring(0,len);
                    List<Integer> ids=prefixes.get(prefix);
                    if (ids==null) continue;
                    for (int id:ids) add(id,ids.size()==1?3.6f:1.1f,"+"+prefix+" phone code");
                    break;
                }
            }
            if (INTERSTATE.matcher(raw).find()) add(codes.get("US"),3.2f,"Interstate route");
            if (BR_HIGHWAY.matcher(raw).find()) add(codes.get("BR"),3.2f,"BR highway");
            if (NZ_ROUTE.matcher(raw).find()) add(codes.get("NZ"),1.15f,"State highway");
            String phrase=" "+Gazetteer.normal(raw)+" ";
            for (Rule s:signs) {
                if (!phrase.contains(" "+s.label+" ")) continue;
                int n=s.candidates.length;
                float weight=n==1?3.1f:n<=3?1.35f:.68f;
                for (int id:s.candidates) add(id,weight,"Sign reads “"+s.label+"”");
            }
        }
        void inspect(float[] sim) {
            int start=names.size(),peak=start;
            float neutral=-1;
            for (int i=start;i<sim.length;i++) {
                if (sim[i]>sim[peak]) peak=i;
                if (clues.get(i-start).candidates.length==0) neutral=Math.max(neutral,sim[i]);
            }
            Rule rule=clues.get(peak-start);
            if (rule.candidates.length==0) return;
            float margin=sim[peak]-neutral;
            boolean animal=rule.group.equals("animal");
            boolean road=rule.group.equals("road");
            // Reject weak matches, especially animals on otherwise empty roads.
            if (sim[peak]<(animal?.27f:.25f) || margin<(animal?.026f:road?.013f:.016f)) return;
            float strength=animal?2.45f:road?1.25f:.85f;
            if (rule.candidates.length==1) strength+=.9f;
            for (int id:rule.candidates) {
                context[id]=strength;
                feature[id]=rule.label;
            }
        }
    }

    static final class Guess {
        final String country,reason;
        final float support;
        Guess(String country,float support,String reason) {
            this.country=country;
            this.support=support;
            this.reason=reason;
        }
    }

    Guess combine(float[] scores,float[] similarity,List<String> words) {
        Evidence votes=new Evidence();
        for (String sign:words) votes.read(sign);
        votes.inspect(similarity);
        float[] visual=new float[names.size()];
        for (int i=0;i<scores.length;i++) visual[specialists[i]]=scores[i];
        int top=0;
        float second=-1;
        for (int i=1;i<names.size();i++) {
            if (similarity[i]>similarity[top]) {
                second=similarity[top];
                top=i;
            } else second=Math.max(second,similarity[i]);
        }
        // A weak zero-shot match can break a tie, but cannot replace the specialist alone.
        float gap=similarity[top]-second;
        int best=0;
        float max=-1,runner=-1;
        for (int i=0;i<names.size();i++) {
            float base=2f*(float)Math.sqrt(visual[i]);
            float scene=.48f*Math.max(0,1-(similarity[top]-similarity[i])/.034f);
            if (i==top && gap>.028f && similarity[top]>.29f) scene+=1.16f;
            float total=base+scene+votes.context[i]+votes.text[i];
            if (total>max) { runner=max; max=total; best=i; }
            else runner=Math.max(runner,total);
        }
        String sign=votes.sign[best],feature=votes.feature[best];
        String reason=sign==null?feature:feature==null?sign:sign+" · "+feature;
        float support=visual[best];
        if (reason!=null) {
            support=Math.max(support,.45f);
            if (votes.text[best]>=3f && max-runner>.7f) support=.82f;
        } else if (top==best && gap>.028f && similarity[top]>.29f) {
            support=Math.max(.4f,support);
            reason="Landscape match";
        }
        if (max-runner<.18f) support=Math.min(support,.45f);
        return new Guess(names.get(best),support,reason);
    }
}
