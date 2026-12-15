package ent.task;

import org.gradle.api.*;
import org.gradle.api.file.*;
import org.gradle.api.provider.*;
import org.gradle.api.tasks.*;

import javax.inject.*;
import java.io.*;
import java.net.*;
import java.nio.file.*;

/** {@code :extractComps} task, extracts Mindustry component sources to a temporary directory. */
public abstract class ExtractCompsTask extends DefaultTask{
    /** @return {@code build} property of {@code version.properties}. */
    public abstract @Input Property<String> getMindustryVersion();

    /** @return {@code type} property of {@code version.properties}. */
    public abstract @Input Property<String> getMindustryType();

    /** @return The directory containing the unprocessed entity component source files. */
    public abstract @OutputDirectory DirectoryProperty getOutputDirectory();

    protected abstract @Inject FileSystemOperations getFileSystemOperations();

    @Inject
    public ExtractCompsTask(ProjectLayout layout){
        getOutputDirectory().convention(layout.getBuildDirectory().dir("fetched-raw"));
    }

    @TaskAction
    public void extract(){
        var out = getOutputDirectory().get().getAsFile();
        getFileSystemOperations().delete(spec -> spec.delete(out));

        var outPath = out.toPath();
        try{
            Files.createDirectories(outPath);
        }catch(IOException e){
            throw new GradleException("Couldn't create output directory", e);
        }

        try{ // Flattening is okay, `mindustry/entities/comp` does not have sub-packages.
            int copied = 0;

            var resources = ExtractCompsTask.class.getClassLoader().getResources("mindustry/entities/comp");
            while(resources.hasMoreElements()){
                var url = resources.nextElement();
                var protocol = url.getProtocol();
                switch(protocol){
                    case "jar" -> {
                        var conn = (JarURLConnection)url.openConnection();
                        conn.setUseCaches(false);

                        var prefix = conn.getEntryName();
                        if(!prefix.endsWith("/")) prefix += "/";

                        try(var jar = conn.getJarFile()){
                            var entries = jar.entries();
                            while(entries.hasMoreElements()){
                                var entry = entries.nextElement();
                                String name;
                                if(entry.isDirectory() || !(name = entry.getName()).startsWith(prefix) || !name.endsWith(".java"))
                                    continue;

                                int index = name.lastIndexOf('/');
                                if(index != -1) name = name.substring(index + 1);

                                try(var input = jar.getInputStream(entry)){
                                    Files.copy(input, outPath.resolve(name));
                                    copied++;
                                }
                            }
                        }
                    }
                    case "file" -> {
                        try(var paths = Files.walk(Path.of(url.toURI()))){
                            var matches = paths.filter(Files::isRegularFile)
                                .filter(path -> path.toString().endsWith(".java"))
                                .iterator();

                            while(matches.hasNext()){
                                var path = matches.next();
                                Files.copy(path, outPath.resolve(path.getFileName()));
                                copied++;
                            }
                        }
                    }
                    default -> throw new IOException("Unsupported resource protocol '" + protocol + "'");
                }
            }

            if(copied == 0) throw new IOException("Sources not found, nothing was copied");
            getLogger().lifecycle("Wrote {} components.", copied);
        }catch(IOException | URISyntaxException e){
            throw new GradleException("Couldn't extract component sources", e);
        }
    }
}
