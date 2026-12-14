package com.donutsuite.ci;

import com.donutsuite.core.AtomicJsonStore;
import com.google.gson.JsonObject;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;

/** Recovery contracts: damaged current data must never destroy the last valid snapshot. */
public final class AtomicPersistenceTest {
    public static void main(String[] args) throws Exception {
        Path dir = Files.createTempDirectory("donutsuite-persistence-");
        try {
            Path file=dir.resolve("config.json"), backup=dir.resolve("config.json.bak");
            AtomicJsonStore store=new AtomicJsonStore(file);
            check(store.read().isEmpty(), "A missing configuration should start empty");
            JsonObject first=new JsonObject();first.addProperty("generation",1);first.addProperty("future-metadata","keep");
            store.write(first);
            JsonObject second=first.deepCopy();second.addProperty("generation",2);store.write(second);
            check(store.read().get("generation").getAsInt()==2,"Latest complete snapshot lost");
            byte[] lastGood=Files.readAllBytes(backup);
            Files.writeString(file,"{ interrupted");
            check(store.read().equals(first),"Damaged current snapshot did not recover");
            store.write(second);
            check(java.util.Arrays.equals(lastGood,Files.readAllBytes(backup)),"Recovery overwrote good backup with damaged bytes");
            check(store.read().get("future-metadata").getAsString().equals("keep"),"Unknown metadata lost");
            Files.delete(file);check(store.read().equals(first),"Missing current snapshot did not recover from backup");
            Files.writeString(file,"[]");Files.writeString(backup,"broken");
            boolean rejected=false;try{store.read();}catch(java.io.IOException expected){rejected=true;}
            check(rejected,"Two invalid snapshots must fail visibly");
            try(var files=Files.list(dir)){check(files.noneMatch(p->p.getFileName().toString().endsWith(".tmp")),"Temporary write leaked");}
            System.out.println("[HOST TEST] PASS atomic writes, corruption recovery, retained metadata, missing current file and invalid-backup rejection");
        } finally {try(var files=Files.walk(dir)){for(Path path:files.sorted(Comparator.reverseOrder()).toList())Files.delete(path);}}
    }
    private static void check(boolean valid,String reason){if(!valid)throw new AssertionError(reason);}
}
