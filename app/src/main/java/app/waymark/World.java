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
    private static final Pattern INTERSTATE=Pattern.compile("(?i)\\b(?:interstate[- ]?|i[- ])\\s*(\\d{1,3})\\b");

    // Only long routes confined to a broad part of the US. Never infer a city
    // from a route number, or speak one side when two corridors disagree.
    static String corridor(List<String> signs) {
        String code=null;
        for (String sign:signs) {
            Matcher match=INTERSTATE.matcher(sign);
            while (match.find()) {
                String area;
                switch(match.group(1)) {
                    case "5": case "15": area="W"; break;
                    case "81": case "95": area="E"; break;
                    case "10": case "20": area="S"; break;
                    case "90": case "94": area="N"; break;
                    default: continue;
                }
                if (code!=null && !code.equals(area)) return null;
                code=area;
            }
        }
        return code;
    }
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

    private static final String[][] LETTERS={
        {"řůě","CZ"},{"ľĺŕô","SK"},{"őű","HU"},{"łśźżń","PL"},{"ģķļņ","LV"},
        {"ėįų","LT"},{"õ","EE PT BR"},{"āēī","LV"},{"ąę","LT PL"},
        {"čšž","HR CZ SK SI RS LT LV"},{"șț","RO"},{"ëç","AL FR"},
        {"ğış","TR"},{"ơưệộầẩế","VN"},{"ã","PT BR"},{"ß","DE AT"},
        {"ñ","ES MX CO PE CL AR PH"},{"ćđ","HR RS BA VN"}
    };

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
        void script(String lower) {
            // Keep diacritics until after this pass. Common letters and short
            // partial readings aren't enough to determine a country.
            if (lower.length()<3) return;
            if (lower.matches(".*[\u0400-\u04ff]{3,}.*")) {
                for (String code:"RU UA KG MN RS BG KZ".split(" ")) add(codes.get(code),.7f,"Cyrillic");
                if (lower.matches(".*[їєґі].*")) add(codes.get("UA"),2.3f,"Ukrainian lettering");
                if (lower.matches(".*[ђћљњџ].*")) add(codes.get("RS"),2.3f,"Serbian lettering");
                if (lower.matches(".*[өү].*")) {
                    add(codes.get("MN"),1.3f,"Cyrillic with Ө or Ү");
                    add(codes.get("KG"),1.3f,"Cyrillic with Ө or Ү");
                }
                if (lower.matches(".*[ыэё].*")) add(codes.get("RU"),1.1f,"Cyrillic with Ы, Э or Ё");
                if (lower.matches(".*(київ|львів|україна|вулиця).*")) add(codes.get("UA"),3.2f,"Ukrainian sign");
                if (lower.matches(".*(бишкек|кыргызстан).*")) add(codes.get("KG"),3.2f,"Kyrgyz sign");
                if (lower.matches(".*(улаанбаатар|монгол).*")) add(codes.get("MN"),3.2f,"Mongolian sign");
                if (lower.matches(".*(софия|българия|пловдив).*")) add(codes.get("BG"),3.2f,"Bulgarian sign");
                if (lower.matches(".*(београд|србија|излаз).*")) add(codes.get("RS"),3.2f,"Serbian sign");
                if (lower.matches(".*(россия|область|улица).*")) add(codes.get("RU"),1.55f,"Russian wording");
            }
            for (String[] row:LETTERS) {
                for (int j=0;j<row[0].length();j++) {
                    char ch=row[0].charAt(j);
                    if (lower.indexOf(ch)<0) continue;
                    for (String code:row[1].split(" ")) add(codes.get(code),row[1].length()==2?1.55f:.65f,
                            "Lettering · "+ch);
                    break;
                }
            }
        }

        void read(String raw) {
            String lower=raw.toLowerCase(Locale.ROOT);
            script(lower);
            Matcher matcher=DOMAIN.matcher(lower);
            while (matcher.find()) {
                String suffix=matcher.group(1);
                Integer id=domains.get(suffix);
                if (id!=null) {
                    boolean shared="ai io me tv co ly to cc".contains(suffix);
                    add(id,shared?.6f:3.8f,"."+suffix+" domain");
                }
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
            int start=names.size();
            float neutral=-1;
            Map<String,Integer> peaks=new HashMap<>();
            for (int i=start;i<sim.length;i++) {
                Rule r=clues.get(i-start);
                if (r.candidates.length==0) neutral=Math.max(neutral,sim[i]);
                else if (!peaks.containsKey(r.group) || sim[i]>sim[peaks.get(r.group)]) peaks.put(r.group,i);
            }
            // One vote per family. Fine details in blurred panoramas are weak
            // hints. Correlated cues cannot accumulate without bound.
            float[] strongest=new float[names.size()];
            for (int peak:peaks.values()) {
                Rule r=clues.get(peak-start);
                float margin=sim[peak]-neutral;
                boolean animal=r.group.equals("animal");
                boolean road=r.group.equals("road");
                boolean terrain=r.group.equals("landscape");
                float minimum=animal?.27f:(road||terrain)?.25f:.265f;
                float lead=animal?.026f:road?.013f:terrain?.016f:.025f;
                if (sim[peak]<minimum || margin<lead) continue;
                float strength=animal?2.45f:road?1.05f:terrain?.8f:.52f;
                if (r.candidates.length==1) strength+=animal?.9f:.3f;
                for (int id:r.candidates) {
                    if (strength>strongest[id]) {
                        strongest[id]=strength;
                        feature[id]=r.label;
                    }
                    context[id]+=strength;
                }
            }
            for (int i=0;i<context.length;i++) context[i]=Math.min(context[i],strongest[i]+.45f);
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
        return combine(scores,similarity,words,null);
    }

    Guess combine(float[] scores,float[] similarity,List<String> words,String roadCountry) {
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
        // The closed-set classifier has Canada but no US label. Compare
        // the independent image embeddings before accepting a Canadian prior.
        int us=codes.get("US"),canada=codes.get("CA");
        if ("India".equals(roadCountry) && best!=codes.get("IN") && votes.text[best]<1.5f
                && !(visual[best]>.7f && (best==codes.get("TH") || best==codes.get("ID") || best==codes.get("MY"))))
            return new Guess("India",.45f,"Indian streetscape match");
        if (best!=us && votes.text[best]<1.5f && ("United States".equals(roadCountry)
                || ((best==canada || visual[best]<.45f) && top==us && similarity[us]>.25f && gap>.009f)
                || (best==canada && votes.text[us]>0 && similarity[us]>similarity[canada]+.01f)))
            return new Guess("United States",.45f,"US streetscape match");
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
