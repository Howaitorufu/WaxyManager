package com.waxy.manager;
import android.content.*;
import android.database.*;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import java.io.*;

public class ApkProvider extends ContentProvider {
    @Override public boolean onCreate(){return true;}
    static Uri uri(Entry e){return Uri.parse("content://com.waxy.manager.apk/"+e.id+".apk");}
    private File file(Uri uri){
        if(!"com.waxy.manager.apk".equals(uri.getAuthority())||uri.getPathSegments().size()!=1)throw new IllegalArgumentException("URI invalide");
        return Store.file(getContext(),uri.getLastPathSegment());
    }
    @Override public String getType(Uri uri){file(uri);return "application/vnd.android.package-archive";}
    @Override public ParcelFileDescriptor openFile(Uri uri,String mode)throws FileNotFoundException{
        if(!"r".equals(mode))throw new FileNotFoundException("Lecture seule");
        return ParcelFileDescriptor.open(file(uri),ParcelFileDescriptor.MODE_READ_ONLY);
    }
    @Override public Cursor query(Uri uri,String[] projection,String selection,String[] args,String sort){
        File f=file(uri);String[] cols=projection==null?new String[]{OpenableColumns.DISPLAY_NAME,OpenableColumns.SIZE}:projection;
        MatrixCursor c=new MatrixCursor(cols);Object[] row=new Object[cols.length];
        for(int i=0;i<cols.length;i++){if(OpenableColumns.SIZE.equals(cols[i]))row[i]=f.length();else if(OpenableColumns.DISPLAY_NAME.equals(cols[i]))row[i]="Waxy-"+f.getName();}
        c.addRow(row);return c;
    }
    @Override public Uri insert(Uri u,ContentValues v){throw new UnsupportedOperationException();}
    @Override public int update(Uri u,ContentValues v,String s,String[] a){throw new UnsupportedOperationException();}
    @Override public int delete(Uri u,String s,String[] a){throw new UnsupportedOperationException();}
}
