package ent.anno;

import arc.struct.*;
import arc.util.*;
import arc.util.io.*;
import com.sun.tools.javac.code.Symbol.*;
import ent.anno.Annotations.*;
import ent.anno.proc.*;
import mindustry.io.*;

import static ent.anno.BaseProcessor.*;
import static javax.lang.model.element.Modifier.*;
import static javax.lang.model.type.TypeKind.*;

/**
 * @author GlFolker
 * @author Anuke
 */
public class TypeIOResolver{
    public static ClassSerializer resolve(EntityProcessor proc){
        var serializer = new ClassSerializer(
            Seq.<ClassSymbol>with(proc.with(TypeIOHandler.class)).add(proc.conv(TypeIO.class)),
            new ObjectMap<>(), new ObjectMap<>(), new ObjectMap<>(), new ObjectMap<>()
        );

        serializer.handlers.sort(Structs.comparing(t -> t.name));
        for(var handler : serializer.handlers){
            for(var e : handler.getEnclosedElements()){
                if(!(e instanceof MethodSymbol m)) continue;

                if(is(m, PUBLIC, STATIC)){
                    var params = m.params;
                    int size = params.size();

                    if(size == 0) continue;
                    String sig = fName(handler) + "." + name(m), ret = fixName(m.getReturnType().toString());

                    boolean isVoid = m.getReturnType().getKind() == VOID;
                    var f = params.get(0).type;
                    ClassSymbol w = proc.conv(Writes.class), r = proc.conv(Reads.class);

                    if(size == 2 && proc.same(f, w)){
                        (sig.endsWith("Net") ? serializer.netWriters : serializer.writers).put(fixName(params.get(1).type.toString()), sig);
                    }else if(size == 1 && proc.same(f, r) && !isVoid){
                        serializer.readers.put(ret, sig);
                    }else if(size == 2 && proc.same(f, r) && !isVoid && proc.same(m.getReturnType(), params.get(1).type)){
                        serializer.mutatorReaders.put(ret, sig);
                    }
                }
            }
        }

        return serializer;
    }

    public static class ClassSerializer{
        public final Seq<ClassSymbol> handlers;
        public final ObjectMap<String, String> writers, readers, mutatorReaders, netWriters;

        public ClassSerializer(Seq<ClassSymbol> handlers, ObjectMap<String, String> writers, ObjectMap<String, String> readers, ObjectMap<String, String> mutatorReaders, ObjectMap<String, String> netWriters){
            this.handlers = handlers;
            this.writers = writers;
            this.readers = readers;
            this.mutatorReaders = mutatorReaders;
            this.netWriters = netWriters;
        }

        public String getNetWriter(String type, String fallback){
            return netWriters.get(type, writers.get(type, fallback));
        }
    }
}
