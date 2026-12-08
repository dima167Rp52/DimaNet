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
    public JSONObject patch(String path,JSONObject body,String token)throws Exception{return request("PATCH",path,body,token);}
    public JSONObject delete(String path,String token)throws Exception{return request("DELETE",path,null,token);}
    public File downloadMedia(String path,File destination,String token)throws Exception{
        if(path==null||!path.startsWith("/uploads/"))throw new IOException("Некорректная ссылка на файл.");
        HttpURLConnection c=(HttpURLConnection)new URL(base+path).openConnection();
        c.setRequestMethod("GET");c.setConnectTimeout(15000);c.setReadTimeout(120000);
        c.setRequestProperty("Authorization","Bearer "+token);
        int code=c.getResponseCode();
        if(code<200||code>=300){c.disconnect();throw new IOException("Не удалось загрузить файл (HTTP "+code+").");}
        try(InputStream in=c.getInputStream();OutputStream out=new FileOutputStream(destination)){
            byte[] buffer=new byte[8192];int n;while((n=in.read(buffer))!=-1)out.write(buffer,0,n);
        }finally{c.disconnect();}
        return destination;
    }

    public JSONObject uploadFile(java.io.File file,int peer,boolean voice,String token)throws Exception{
        String boundary="----DimaNet"+java.util.UUID.randomUUID().toString().replace("-","");
        HttpURLConnection c=(HttpURLConnection)new URL(base+"/api/upload").openConnection();
        c.setRequestMethod("POST");c.setConnectTimeout(15000);c.setReadTimeout(120000);
        c.setDoOutput(true);c.setRequestProperty("Authorization","Bearer "+token);
        c.setRequestProperty("Content-Type","multipart/form-data; boundary="+boundary);
        try(OutputStream out=c.getOutputStream();FileInputStream in=new FileInputStream(file)){
            writePart(out,boundary,"to",String.valueOf(peer));
            if(voice)writePart(out,boundary,"voice_message","1");
            String filename=file.getName().replace("\\","_").replace("\"","_").replaceFirst("^upload_[0-9]+_","");
            out.write(("--"+boundary+"\r\nContent-Disposition: form-data; name=\"file\"; filename=\""+filename+"\"\r\nContent-Type: application/octet-stream\r\n\r\n").getBytes(StandardCharsets.UTF_8));
            byte[] buf=new byte[8192];int n;while((n=in.read(buf))!=-1)out.write(buf,0,n);
            out.write(("\r\n--"+boundary+"--\r\n").getBytes(StandardCharsets.UTF_8));out.flush();
        }
        int code=c.getResponseCode();InputStream stream=code>=200&&code<300?c.getInputStream():c.getErrorStream();
        String response;try(InputStream in=stream;ByteArrayOutputStream out=new ByteArrayOutputStream()){
            byte[] b=new byte[8192];int n;while((n=in.read(b))!=-1)out.write(b,0,n);response=out.toString("UTF-8");
        }finally{c.disconnect();}
        JSONObject result=new JSONObject(response);
        if(code<200||code>=300||!result.optBoolean("success",false))throw new IOException(result.optString("error","Ошибка загрузки ("+code+")"));
        return result;
    }
    private void writePart(OutputStream out,String boundary,String name,String value)throws IOException{
        out.write(("--"+boundary+"\r\nContent-Disposition: form-data; name=\""+name+"\"\r\n\r\n"+value+"\r\n").getBytes(StandardCharsets.UTF_8));
    }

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
