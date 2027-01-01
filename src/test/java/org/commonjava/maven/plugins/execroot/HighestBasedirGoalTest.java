/*
 *    Copyright 2011-2027 the original author or authors.
 *
 *    Licensed under the Apache License, Version 2.0 (the "License");
 *    you may not use this file except in compliance with the License.
 *    You may obtain a copy of the License at
 *
 *       https://www.apache.org/licenses/LICENSE-2.0
 *
 *    Unless required by applicable law or agreed to in writing, software
 *    distributed under the License is distributed on an "AS IS" BASIS,
 *    WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 *    See the License for the specific language governing permissions and
 *    limitations under the License.
 */
package org.commonjava.maven.plugins.execroot;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.io.File;
import java.lang.reflect.Field;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Properties;

import org.apache.maven.execution.MavenSession;
import org.apache.maven.plugin.MojoExecutionException;
import org.apache.maven.plugin.testing.SilentLog;
import org.apache.maven.plugin.testing.stubs.MavenProjectStub;
import org.eclipse.aether.RepositorySystemSession;
import org.eclipse.aether.repository.LocalRepository;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Tests for {@link HighestBasedirGoal}.
 */
public class HighestBasedirGoalTest {

    /** Temporary directory for creating project structures. */
    @TempDir
    File tempDir;

    /**
     * Instantiates a new highest basedir goal test.
     */
    public HighestBasedirGoalTest() {
    }

    /**
     * {@link HighestBasedirGoal#getContextKey()} must return the well-known constant.
     */
    @Test
    void contextKeyReturnsCorrectValue() {
        HighestBasedirGoal mojo = new HighestBasedirGoal();
        Assertions.assertEquals(HighestBasedirGoal.HIGHEST_DIR_CONTEXT_KEY, mojo.getContextKey());
    }

    /**
     * {@link HighestBasedirGoal#getLogLabel()} must return a human-readable label.
     */
    @Test
    void logLabelReturnsCorrectValue() {
        HighestBasedirGoal mojo = new HighestBasedirGoal();
        Assertions.assertEquals("Highest basedir", mojo.getLogLabel());
    }

    /**
     * With a single project the returned directory must equal that project's basedir.
     *
     * @throws Exception
     *             the exception
     */
    @Test
    void findDirectoryWithSingleProjectReturnsItsBasedir() throws Exception {
        File projectDir = tempDir.toPath().resolve("project").toFile();
        projectDir.mkdirs();

        TestMavenProject project = new TestMavenProject("com.example", "artifact", projectDir);
        HighestBasedirGoal mojo = createMojo(List.of(project), tempDir.toPath().resolve("localrepo").toFile());

        File result = mojo.findDirectory();

        Assertions.assertEquals(projectDir, result);
    }

    /**
     * Missing and duplicate base directories do not introduce extra candidates.
     */
    @Test
    void findDirectoryIgnoresMissingAndDuplicateBasedirs() throws Exception {
        TestMavenProject missing = new TestMavenProject("com.example", "missing", null);
        TestMavenProject project = new TestMavenProject("com.example", "project", tempDir);
        HighestBasedirGoal mojo = createMojo(List.of(project, missing, project),
                tempDir.toPath().resolve("localrepo").toFile());

        Assertions.assertEquals(tempDir, mojo.findDirectory());
    }

    /**
     * With a parent directory that contains a child, the parent (alphabetically first path) must be returned.
     *
     * @throws Exception
     *             the exception
     */
    @Test
    void findDirectoryWithParentChildHierarchyReturnsParent() throws Exception {
        File parentDir = tempDir.toPath().resolve("parent").toFile();
        File childDir = parentDir.toPath().resolve("child").toFile();
        parentDir.mkdirs();
        childDir.mkdirs();

        TestMavenProject parent = new TestMavenProject("com.example", "parent", parentDir);
        TestMavenProject child = new TestMavenProject("com.example", "child", childDir);

        HighestBasedirGoal mojo = createMojo(Arrays.asList(parent, child),
                tempDir.toPath().resolve("localrepo").toFile());

        File result = mojo.findDirectory();

        Assertions.assertEquals(parentDir, result);
    }

    /**
     * When all projects are located inside the local repository they are all filtered out, and a
     * {@link MojoExecutionException} must be thrown.
     *
     * @throws Exception
     *             the exception
     */
    @Test
    void findDirectoryThrowsWhenAllProjectsAreInsideLocalRepository() throws Exception {
        File localRepo = tempDir.toPath().resolve("localrepo").toFile();
        // Project lives inside the local repository
        File insideRepoDir = localRepo.toPath().resolve("com/example/artifact/1.0").toFile();
        insideRepoDir.mkdirs();

        TestMavenProject project = new TestMavenProject("com.example", "artifact", insideRepoDir);
        HighestBasedirGoal mojo = createMojo(List.of(project), localRepo);

        Assertions.assertThrows(MojoExecutionException.class, () -> mojo.findDirectory());
    }

    /**
     * When two projects are in sibling directories that do not share a common root, a {@link MojoExecutionException}
     * must be thrown.
     *
     * @throws Exception
     *             the exception
     */
    @Test
    void findDirectoryThrowsWhenProjectsDoNotShareCommonRoot() throws Exception {
        File rootA = tempDir.toPath().resolve("rootA").toFile();
        File rootB = tempDir.toPath().resolve("rootB").toFile();
        rootA.mkdirs();
        rootB.mkdirs();

        TestMavenProject projectA = new TestMavenProject("com.example", "a", rootA);
        TestMavenProject projectB = new TestMavenProject("com.example", "b", rootB);

        HighestBasedirGoal mojo = createMojo(Arrays.asList(projectA, projectB),
                tempDir.toPath().resolve("localrepo").toFile());

        Assertions.assertThrows(MojoExecutionException.class, () -> mojo.findDirectory());
    }

    /**
     * Projects whose basedir starts with the local repository path must be ignored, and only the project outside the
     * repository is returned.
     *
     * @throws Exception
     *             the exception
     */
    @Test
    void findDirectorySkipsProjectsInsideLocalRepository() throws Exception {
        File localRepo = tempDir.toPath().resolve("localrepo").toFile();
        File projectInsideRepo = localRepo.toPath().resolve("com/example/artifact/1.0").toFile();
        projectInsideRepo.mkdirs();

        File realProjectDir = tempDir.toPath().resolve("realproject").toFile();
        realProjectDir.mkdirs();

        TestMavenProject insideRepo = new TestMavenProject("com.example", "inside-repo", projectInsideRepo);
        TestMavenProject realProject = new TestMavenProject("com.example", "real", realProjectDir);

        HighestBasedirGoal mojo = createMojo(Arrays.asList(insideRepo, realProject), localRepo);

        File result = mojo.findDirectory();

        Assertions.assertEquals(realProjectDir, result);
    }

    /**
     * execute() must set the project property to the highest basedir path.
     *
     * @throws Exception
     *             the exception
     */
    @Test
    void executeSetsMavenProjectProperty() throws Exception {
        File projectDir = tempDir.toPath().resolve("project").toFile();
        projectDir.mkdirs();

        TestMavenProject reactor = new TestMavenProject("com.example", "artifact", projectDir);
        TestMavenProject currentProject = new TestMavenProject("test", "current", tempDir);

        HighestBasedirGoal mojo = createMojo(List.of(reactor), tempDir.toPath().resolve("localrepo").toFile());
        setField(mojo, "currentProject", currentProject);

        mojo.execute();

        Assertions.assertEquals(projectDir.getAbsolutePath(),
                currentProject.getProperties().getProperty("testHighestBasedirProperty"),
                "Project property must be set to the highest basedir");
    }

    // -------------------------------------------------------------------------
    // Helpers
    // -------------------------------------------------------------------------

    /**
     * Creates a fully-wired {@link HighestBasedirGoal} with the given reactor projects and local repository base
     * directory.
     *
     * @param projects
     *            the projects
     * @param localRepoDir
     *            the local repo dir
     *
     * @return the highest basedir goal
     *
     * @throws Exception
     *             the exception
     */
    private HighestBasedirGoal createMojo(List<TestMavenProject> projects, File localRepoDir) throws Exception {
        HighestBasedirGoal mojo = new HighestBasedirGoal();
        mojo.setLog(new SilentLog());
        mojo.setPluginContext(new HashMap<>());
        setField(mojo, "property", "testHighestBasedirProperty");
        setField(mojo, "quiet", false);
        setField(mojo, "systemProperty", false);
        setField(mojo, "skip", false);
        setField(mojo, "projects", projects);

        TestMavenProject currentProject = projects.isEmpty() ? new TestMavenProject("test", "current", tempDir)
                : projects.get(0);
        setField(mojo, "currentProject", currentProject);

        // Mock the MavenSession → RepositorySystemSession → LocalRepository chain
        LocalRepository localRepository = new LocalRepository(localRepoDir.toPath());
        RepositorySystemSession repositorySession = mock(RepositorySystemSession.class);
        when(repositorySession.getLocalRepository()).thenReturn(localRepository);
        MavenSession session = mock(MavenSession.class);
        when(session.getRepositorySession()).thenReturn(repositorySession);
        setField(mojo, "session", session);

        return mojo;
    }

    /**
     * A {@link MavenProjectStub} with stable {@link Properties} and configurable basedir.
     */
    static class TestMavenProject extends MavenProjectStub {

        /** The properties. */
        private final Properties properties = new Properties();

        /** The basedir. */
        private final File basedir;

        /**
         * Instantiates a new test maven project.
         *
         * @param groupId
         *            the group id
         * @param artifactId
         *            the artifact id
         * @param basedir
         *            the basedir
         */
        TestMavenProject(String groupId, String artifactId, File basedir) {
            setGroupId(groupId);
            setArtifactId(artifactId);
            this.basedir = basedir;
        }

        @Override
        public Properties getProperties() {
            return properties;
        }

        @Override
        public File getBasedir() {
            return basedir;
        }
    }

    /**
     * Sets the value of a (possibly non-public) field declared anywhere in the class hierarchy.
     *
     * @param target
     *            the target
     * @param name
     *            the name
     * @param value
     *            the value
     *
     * @throws Exception
     *             the exception
     */
    private static void setField(Object target, String name, Object value) throws Exception {
        Class<?> clazz = target.getClass();
        while (clazz != null) {
            try {
                Field field = clazz.getDeclaredField(name);
                field.setAccessible(true);
                field.set(target, value);
                return;
            } catch (NoSuchFieldException e) {
                clazz = clazz.getSuperclass();
            }
        }
        throw new NoSuchFieldException("Field '" + name + "' not found in hierarchy of " + target.getClass());
    }

}
