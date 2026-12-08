package com.dima.dimanet;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import org.json.JSONArray;
import org.json.JSONObject;

public class LocalStore extends SQLiteOpenHelper {
    public LocalStore(Context c){super(c,"dima_net_cache.db",null,1);}
    @Override public void onCreate(SQLiteDatabase db){
        db.execSQL("CREATE TABLE contacts (account TEXT NOT NULL, id INTEGER NOT NULL, data TEXT NOT NULL, PRIMARY KEY(account,id))");
        db.execSQL("CREATE TABLE messages (account TEXT NOT NULL, peer INTEGER NOT NULL, id INTEGER NOT NULL, data TEXT NOT NULL, PRIMARY KEY(account,peer,id))");
    }
    @Override public void onUpgrade(SQLiteDatabase db,int oldVersion,int newVersion){}
    public synchronized void saveContacts(String account,JSONArray items){
        SQLiteDatabase db=getWritableDatabase();db.beginTransaction();
        try{db.delete("contacts","account=?",new String[]{account});
            for(int i=0;i<items.length();i++){JSONObject o=items.optJSONObject(i);if(o==null)continue;
                ContentValues v=new ContentValues();v.put("account",account);v.put("id",o.optInt("id"));v.put("data",o.toString());db.insertWithOnConflict("contacts",null,v,SQLiteDatabase.CONFLICT_REPLACE);}
            db.setTransactionSuccessful();
        }finally{db.endTransaction();}
    }
    public synchronized JSONArray getContacts(String account){JSONArray a=new JSONArray();try(Cursor c=getReadableDatabase().query("contacts",new String[]{"data"},"account=?",new String[]{account},null,null,"id")){
        while(c.moveToNext())try{a.put(new JSONObject(c.getString(0)));}catch(Exception ignored){}}
        return a;
    }
    public synchronized void saveMessages(String account,int peer,JSONArray items){
        SQLiteDatabase db=getWritableDatabase();db.beginTransaction();
        try{db.delete("messages","account=? AND peer=?",new String[]{account,String.valueOf(peer)});
            for(int i=0;i<items.length();i++){JSONObject o=items.optJSONObject(i);if(o==null)continue;
                ContentValues v=new ContentValues();v.put("account",account);v.put("peer",peer);v.put("id",o.optInt("id"));v.put("data",o.toString());db.insertWithOnConflict("messages",null,v,SQLiteDatabase.CONFLICT_REPLACE);}
            db.setTransactionSuccessful();
        }finally{db.endTransaction();}
    }
    public synchronized JSONArray getMessages(String account,int peer){JSONArray a=new JSONArray();try(Cursor c=getReadableDatabase().query("messages",new String[]{"data"},"account=? AND peer=?",new String[]{account,String.valueOf(peer)},null,null,"id")){
        while(c.moveToNext())try{a.put(new JSONObject(c.getString(0)));}catch(Exception ignored){}}
        return a;
    }
}
