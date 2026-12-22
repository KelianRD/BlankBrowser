package org.mozilla.fenix;

import com.google.protobuf.CodedInputStream;
import java.io.*;
import java.util.*;

/** Read only numeric signal data and library-relative frames from Android tombstones. */
final class NativeReport {
    static String decode(InputStream stream) throws IOException {
        CodedInputStream in = CodedInputStream.newInstance(stream);
        in.setSizeLimit(8388608);
        int tid = -1;
        String signal = "";
        Map<Integer,String> traces = new HashMap<>();
        for (int tag; (tag=in.readTag())!=0;) {
            if (tag==48) tid=in.readUInt32();
            else if (tag==82) {
                CodedInputStream s=CodedInputStream.newInstance(in.readByteArray());
                int num=0, code=0;
                for (int t; (t=s.readTag())!=0;) {
                    if (t==8) num=s.readInt32();
                    else if (t==24) code=s.readInt32();
                    else s.skipField(t);
                }
                signal="Signal "+num+" / code "+code+"\n";
            } else if (tag==130) {
                CodedInputStream entry=CodedInputStream.newInstance(in.readByteArray());
                int key=0;
                String trace="";
                for (int t; (t=entry.readTag())!=0;) {
                    if (t==8) key=entry.readUInt32();
                    else if (t==18) trace=frames(CodedInputStream.newInstance(entry.readByteArray()));
                    else entry.skipField(t);
                }
                traces.put(key,trace);
            } else in.skipField(tag);
        }
        return signal+traces.getOrDefault(tid,"");
    }
    private static String frames(CodedInputStream in) throws IOException {
        StringBuilder out=new StringBuilder();
        int count=0;
        for (int t; count<10 && (t=in.readTag())!=0;) {
            if (t!=34) { in.skipField(t); continue; }
            CodedInputStream f=CodedInputStream.newInstance(in.readByteArray());
            long pc=0;
            String name="";
            for (int tag; (tag=f.readTag())!=0;) {
                if (tag==8) pc=f.readUInt64();
                else if (tag==50) name=new File(f.readString()).getName();
                else f.skipField(tag);
            }
            if (!name.matches("lib[a-zA-Z0-9_+.-]{1,48}\\.so")) continue;
            out.append(name).append(" +0x").append(Long.toHexString(pc)).append("\n");
            count++;
        }
        return out.toString();
    }
}
