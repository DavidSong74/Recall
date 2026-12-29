package io.recall.voice;

import android.app.*;
import android.content.*;
import android.net.Uri;
import android.os.Build;
import org.json.*;
import java.util.*;
import static io.recall.voice.Logic.*;

public class Reviews extends BroadcastReceiver {
    static final String CHANNEL="reviews";
    static final String[] GRADES={"Again","Hard","Good","Easy"};
    static final int ID=15;
    static SharedPreferences db(Context c){ return c.getSharedPreferences("deck",0); }
    static class Card {
        String id=UUID.randomUUID().toString(), front, back;
        long due=System.currentTimeMillis()+MIN;
        int interval;
        Card(String f,String b){front=f;back=b;}
        static Card read(String key,String json){

            try {
                JSONArray a=new JSONArray(json);
                Card row=new Card(a.getString(0),a.getString(1)); row.id=key; row.due=a.getLong(2); row.interval=a.getInt(3); return row;
            } catch(JSONException e){throw new IllegalStateException(e);}
        }
        void save(Context c){
            db(c).edit().putString(id,new JSONArray().put(front).put(back).put(due).put(interval).toString()).apply();
        }
        String token(){return id+"/"+due;}
    }
    static List<Card> cards(Context c){
        List<Card> all=new ArrayList<>();
        for(Map.Entry<String,?> e:db(c).getAll().entrySet()) all.add(Card.read(e.getKey(),(String)e.getValue()));
        all.sort(Comparator.comparingLong(x->x.due));
        return all;
    }
    static boolean enabled(Context c){
        NotificationManager nm=c.getSystemService(NotificationManager.class);
        NotificationChannel channel=new NotificationChannel(CHANNEL,"Due cards",NotificationManager.IMPORTANCE_DEFAULT);
        channel.setSound(null,null);
        nm.createNotificationChannel(channel);
        return nm.areNotificationsEnabled() && nm.getNotificationChannel(CHANNEL).getImportance()!=0;
    }
    static PendingIntent action(Context c,String verb,String token){
        Intent i=new Intent(c,Reviews.class).setAction(verb).setData(Uri.parse("recall://review/"+token));
        return PendingIntent.getBroadcast(c,0,i,PendingIntent.FLAG_IMMUTABLE);
    }
    static Notification.Action button(Context c,Card card,String title){
        return new Notification.Action.Builder(null,title,action(c,title,card.token())).build();
    }
    static boolean large(Context c){
        return c.getSharedPreferences("prefs",0).getBoolean("large",false)
            && android.provider.Settings.canDrawOverlays(c);
    }
    static BroadcastReceiver wake;
    static void watch(Context c,boolean active){
        Context app=c.getApplicationContext();
        if(!active && wake!=null){app.unregisterReceiver(wake);wake=null;}
        if(!active || wake!=null)return;
        wake=new BroadcastReceiver(){
            public void onReceive(Context context,Intent intent){
                new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(()->showLocked(app),250);
            }
        };
        IntentFilter f=new IntentFilter(Intent.ACTION_SCREEN_ON);
        if(Build.VERSION.SDK_INT>=33)app.registerReceiver(wake,f,Context.RECEIVER_NOT_EXPORTED);
        else app.registerReceiver(wake,f);
    }
    static void showLocked(Context c){
        if(!large(c) || !enabled(c) || !c.getSystemService(KeyguardManager.class).isKeyguardLocked())return;
        List<Card> all=cards(c);
        if(all.isEmpty()||all.get(0).due>System.currentTimeMillis())return;
        try{
            c.startActivity(new Intent(c,LockCard.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_SINGLE_TOP));
        }catch(SecurityException denied){android.util.Log.w("Recall","Using notification",denied);}
    }
    static void refresh(Context c){refresh(c,null);}
    static void refresh(Context c,String reveal){
        NotificationManager nm=c.getSystemService(NotificationManager.class);
        AlarmManager am=c.getSystemService(AlarmManager.class);
        PendingIntent alarm=action(c,"Due","alarm");
        am.cancel(alarm);
        List<Card> list=cards(c);
        boolean big=large(c)&&enabled(c)&&!list.isEmpty()&&list.get(0).due<=System.currentTimeMillis();
        watch(c,big);
        if(list.isEmpty() || !enabled(c)){nm.cancel(ID);return;}
        Card card=list.get(0);
        long now=System.currentTimeMillis();
        if(card.due>now){
            nm.cancel(ID);
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,card.due,alarm);
            return;
        }
        boolean shown=card.token().equals(reveal);
        String content=shown?card.back:card.front;
        Notification.Builder n=new Notification.Builder(c,CHANNEL)
            .setSmallIcon(R.drawable.wave).setVisibility(Notification.VISIBILITY_PUBLIC)
            .setContentTitle(shown?"Answer":"Recall • Think of the answer")
            .setContentText(content).setStyle(new Notification.BigTextStyle().bigText(content))
            .setOnlyAlertOnce(true).setShowWhen(false)
            .setContentIntent(PendingIntent.getActivity(c,0,new Intent(c,Main.class)
                .setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),PendingIntent.FLAG_IMMUTABLE))
            .setDeleteIntent(action(c,"Later",card.token()));
        if(shown){
            for(String grade:new String[]{"Again","Good","Easy"}) n.addAction(button(c,card,grade));
        } else {
            n.addAction(button(c,card,"Reveal")).addAction(button(c,card,"Later"));
        }
        nm.notify(ID,n.build());
        if(big && reveal==null && !(c instanceof Activity))showLocked(c);
        // Retry an unanswered prompt tomorrow, even if the OS clears it.
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,now+(big?15*MIN:DAY),alarm);
    }
    static void grade(Context c,Card card,String verb){
        String stored=db(c).getString(card.id,null);
        if(stored==null || Card.read(card.id,stored).due!=card.due)return;
        long delay=60*MIN;
        if(!verb.equals("Later")){
            card.interval=days(card.interval,verb);
            delay=card.interval==0?10*MIN:card.interval*DAY;
        }
        card.due=System.currentTimeMillis()+delay;
        card.save(c);
        refresh(c);
    }
    @Override public void onReceive(Context c,Intent i){
        String verb=i.getAction();
        if(i.getData()==null || "Due".equals(verb)){refresh(c);return;}
        List<Card> list=cards(c);
        if(list.isEmpty())return;
        Card card=list.get(0);
        if(!i.getData().getPath().equals("/"+card.token()))return;
        if("Reveal".equals(verb)) refresh(c,card.token());
        else grade(c,card,verb);
    }
}
