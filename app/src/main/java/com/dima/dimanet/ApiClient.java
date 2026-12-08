package com.dima.dimanet;

import org.json.JSONObject;
import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

public class ApiClient {
    private String base;
    public ApiClient(String base){setBase(base);}
    public void setBase(String value){base=value==null?"":value.trim().replaceAll("/+$","");}
    public JSONObject get(String path,String token)throws Exception{return request("GET",path,null,token);}
    public JSONObject post(String path,JSONObject body,String token)throws Exception{return request("POST",path,body,token);}
    private JSONObject request(String method,String path,JSONObject body,String token)throws Exception{
        if(base.isEmpty())throw new IOException("Не указан адрес сервера.");
        HttpURLConnection c=(HttpURLConnection)new URL(base+path).openConnection();
        c.setRequestMethod(method);c.setConnectTimeout(10000);c.setReadTimeout(15000);
        c.setRequestProperty("Accept","application/json");
        if(token!=null&&!token.isEmpty())c.setRequestProperty("Authorization","Bearer "+token);
        if(body!=null){c.setDoOutput(true);c.setRequestProperty("Content-Type","application/json; charset=utf-8");
            try(OutputStream out=c.getOutputStream()){out.write(body.toString().getBytes(StandardCharsets.UTF_8));}}
        int code=c.getResponseCode();InputStream stream=code>=200&&code<300?c.getInputStream():c.getErrorStream();
        String response;
        try(InputStream in=stream;ByteArrayOutputStream out=new ByteArrayOutputStream()){
            byte[] buffer=new byte[8192];int n;while((n=in.read(buffer))!=-1)out.write(buffer,0,n);
            response=out.toString("UTF-8");
        }finally{c.disconnect();}
        JSONObject result=new JSONObject(response);
        if(code<200||code>=300||!result.optBoolean("success",false))
            throw new IOException(result.optString("error","Ошибка сервера ("+code+")"));
        return result;
    }
}
