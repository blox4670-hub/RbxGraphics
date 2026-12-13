package com.zertax.rbxgraphics;

import android.content.*;
import android.graphics.*;
import android.view.View;
import org.json.*;
import java.util.*;
import java.text.DateFormat;

final class Results {
    static JSONArray history(Context c) {
        try { return new JSONArray(c.getSharedPreferences("bench",0).getString("runs","[]")); }
        catch (JSONException e) { return new JSONArray(); }
    }

    static void save(Context c, Benchmark b) throws JSONException {
        JSONArray old = history(c);
        JSONArray runs = new JSONArray().put(new JSONObject()
                .put("manual",b.manual).put("method","window").put("mode",b.standard?"standard":"unchanged").put("gaps",b.skipped)
                .put("csv",b.result(System.currentTimeMillis())).put("fps",new JSONArray(b.graph)));
        for (int i=0; i<Math.min(19,old.length()); i++) runs.put(old.get(i));
        c.getSharedPreferences("bench",0).edit().putString("runs",runs.toString()).apply();
    }

    static String csv(JSONArray runs) throws JSONException {
        StringBuilder csv=new StringBuilder(Benchmark.HEADER)
            .append(",extrema_method,game_mode,discontinuities,manual_confirmation\r\n");
        for(int i=0;i<runs.length();i++){
            JSONObject r=runs.getJSONObject(i);
            csv.append(r.getString("csv")).append(',').append(r.optString("method","instant"))
                .append(',').append(r.optString("mode","unknown")).append(',')
                .append(r.optString("gaps","")).append(',').append(r.optString("manual","")).append("\r\n");
        }
        return csv.toString();
    }

    static String[] fields(JSONObject run) {
        return run.optString("csv").split(",",-1);
    }
    static String title(JSONObject run) {
        String[] f = fields(run);
        return DateFormat.getDateTimeInstance(DateFormat.SHORT,DateFormat.MEDIUM)
            .format(new Date(Long.parseLong(f[0])))+" · "+Math.round(Double.parseDouble(f[1]))+" s";
    }
    static String summary(JSONObject run) {
        String[] f = fields(run);
        String method=run.has("method")?Lang.t("Extremos por ventana"):Lang.t("Anterior · extremos instantáneos");
        if(run.optBoolean("manual"))method+=" · "+Lang.t("Confirmación manual");
        if(run.optInt("gaps")>0)method+=" · "+Lang.t("Muestras incompletas");
        return title(run)+"\n"+method+"\n"+f[3]+" FPS   ↓ "+f[4]+"   ↑ "+f[5]+"\n1% Low "+f[6]+"   ·   0.1% Low "+f[7]
            +"\n"+f[8]+" ms   ·   "+f[2]+" "+Lang.t("intervalos")+"   ·   "+f[9]+" "+Lang.t("microtirones")
            +"\n"+Lang.t("Batería") + " ↑ "+(f[10].isEmpty()?"—":f[10]+" °C")
            +"   RAM ↓ "+(f[11].isEmpty()?"—":f[11]+" MiB");
    }

    static class Chart extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final JSONArray[] lines = new JSONArray[2];
        Chart(Context c) { super(c); }
        void show(JSONObject first, JSONObject second) {
            lines[0]=first.optJSONArray("fps");
            lines[1]=second==null?null:second.optJSONArray("fps");
            invalidate();
        }
        @Override protected void onDraw(Canvas canvas) {
            float density=getResources().getDisplayMetrics().density;
            float left=44*density, h=getHeight()-24*density, w=getWidth()-left-18*density;
            int count=1;
            double peak=30;
            for (JSONArray a: lines) if(a!=null) {
                count=Math.max(count,a.length());
                for(int i=0;i<a.length();i++) peak=Math.max(peak,a.optDouble(i));
            }
            int top=(int)Math.ceil(peak/10)*10;
            paint.setTextSize(11*density);
            paint.setColor(MainActivity.MUTED);
            paint.setStrokeWidth(density);
            for(int j=0;j<=2;j++){
                float y=12*density+h*j/2;
                canvas.drawText(""+(top*(2-j)/2),0,y,paint);
                canvas.drawLine(left,y,left+w,y,paint);
            }
            canvas.drawText("FPS",0,getHeight()-density,paint);
            canvas.drawText(count+" s",left+w-18*density,getHeight()-density,paint);
            paint.setStrokeWidth(2*density);
            for(int k=1;k>=0;k--){
                JSONArray a=lines[k];
                if(a==null)continue;
                paint.setColor(k==0?MainActivity.MINT:0xffffb772);
                float x=left,y=0;
                for(int i=0;i<a.length();i++){
                    float nx=left+w*(i+1)/count,ny=12*density+h*(1-(float)a.optDouble(i)/top);
                    canvas.drawLine(x,i==0?ny:y,nx,ny,paint);
                    x=nx;y=ny;
                }
            }
        }
    }
}
