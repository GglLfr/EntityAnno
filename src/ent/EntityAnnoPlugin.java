package ent;

import ent.task.*;
import org.gradle.api.*;
import org.gradle.api.file.*;
import org.gradle.api.plugins.*;
import org.gradle.api.tasks.bundling.*;
import org.gradle.api.tasks.compile.*;

import java.io.*;
import java.util.*;

/**
 * Gradle plugin for creating necessary entity component generation classes.
 * @author GlFolker
 */
public class EntityAnnoPlugin implements Plugin<Project>{
    @Override
    public void apply(Project project){
        var exts = project.getExtensions();
        var layout = project.getLayout();
        var plugins = project.getPlugins();
        var tasks = project.getTasks();

        var ext = exts.create("entityAnno", EntityAnnoExtension.class);
        var revisionDir = ext.getRevisionDir();
        var fetchPackage = ext.getFetchPackage();
        var genSrcPackage = ext.getGenSrcPackage();
        var genPackage = ext.getGenPackage();

        // Apply 'java' plugin.
        plugins.apply("java");

        String mindustryVersion, mindustryType;
        try(var stream = EntityAnnoPlugin.class.getClassLoader().getResourceAsStream("version.properties")){
            if(stream == null)
                throw new IOException("Missing resource; fix your dependency specs in `build.gradle[.kts]`");

            var props = new Properties();
            props.load(stream);

            mindustryVersion = props.getProperty("build");
            mindustryType = props.getProperty("type");

            if(mindustryVersion == null || mindustryType == null)
                throw new IOException("Missing `build` or `type` properties");
        }catch(IOException e){
            throw new GradleException("Couldn't read `version.properties`", e);
        }

        var extractComps = tasks.register("extractComps", ExtractCompsTask.class, t -> {
            t.setDescription("Extracts Mindustry raw entity sources.");

            t.getMindustryVersion().set(mindustryVersion);
            t.getMindustryType().set(mindustryType);
        });
        var processComps = tasks.register("processComps", ProcessCompsTask.class, t -> {
            t.setDescription("Processes Mindustry raw entity sources into a vanilla-source for EntityAnno.");

            t.getSources().from(extractComps.flatMap(ExtractCompsTask::getOutputDirectory));
            t.getFetchPackage().set(fetchPackage);
        });

        // Add `processComps`'s output as a Java source set.
        exts.getByType(JavaPluginExtension.class)
            .getSourceSets().named("main", sourceSet ->
                sourceSet.getJava().srcDir(processComps.flatMap(ProcessCompsTask::getOutputDirectory))
            );

        // Configure annotation processor inputs.
        tasks.withType(JavaCompile.class).configureEach(t -> t.getOptions().getCompilerArgumentProviders().add(() -> {
            List<String> cmd = new ArrayList<>();
            var srcCacheDir = layout.getBuildDirectory().dir("src-cache");

            cmd.add(genPackage.map(p -> "-AgenPackage=" + p).get());
            cmd.add(fetchPackage.map(p -> "-AfetchPackage=" + p).get());
            cmd.add(srcCacheDir.map(p -> "-AcacheDir=" + p.getAsFile().getAbsolutePath()).get());
            cmd.add(revisionDir.map(p -> "-ArevisionDir=" + p.getAsFile().getAbsolutePath()).get());

            return cmd;
        }));

        // Exclude fetched and generation source classes.
        tasks.withType(Jar.class).configureEach(t -> {
            t.getInputs().property("fetchPackage", fetchPackage);
            t.getInputs().property("genSrcPackage", genSrcPackage);

            t.setDuplicatesStrategy(DuplicatesStrategy.EXCLUDE);
            t.exclude(e -> {
                var path = e.getRelativePath().getPathString();
                var fetch = fetchPackage.get().replace('.', '/');
                var generated = genSrcPackage.get().replace('.', '/');

                return path.equals(fetch) || path.startsWith(fetch + "/") || path.equals(generated) || path.startsWith(generated + "/");
            });
        });
    }
}