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
package com.github.hazendaz.maven.directory_maven_plugin;

import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.StringReader;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.List;

import javax.xml.parsers.DocumentBuilderFactory;

import org.apache.maven.plugin.MojoExecutionException;
import org.apache.maven.plugin.logging.Log;
import org.apache.maven.plugin.testing.SilentLog;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.xml.sax.InputSource;

/**
 * Tests for {@link HelpMojo}.
 */
public class HelpMojoTest {

    /**
     * Instantiates a new help mojo test.
     */
    public HelpMojoTest() {
    }

    /**
     * An empty goal filter lists all goals, including their required parameters.
     */
    @Test
    void emptyGoalListsDetailedHelp() throws Exception {
        HelpMojo mojo = new HelpMojo();
        Log log = mock(Log.class);
        when(log.isInfoEnabled()).thenReturn(true);
        mojo.setLog(log);
        setField(mojo, "detail", true);
        setField(mojo, "goal", "");

        mojo.execute();

        verify(log).info(contains("directory:execution-root"));
        verify(log).info(contains("directory:highest-basedir"));
        verify(log).info(contains("Required: Yes"));
    }

    /**
     * execute() should parse plugin-help and run successfully even when lineLength/indentSize are non-positive,
     * covering default-value fallback branches.
     *
     * @throws Exception
     *             the exception
     */
    @Test
    void executeUsesDefaultLineLengthAndIndentWhenNonPositive() throws Exception {
        HelpMojo mojo = new HelpMojo();
        mojo.setLog(new SilentLog());
        setField(mojo, "lineLength", 0);
        setField(mojo, "indentSize", 0);

        Assertions.assertDoesNotThrow(() -> mojo.execute());

        Assertions.assertEquals(80, getIntField(mojo, "lineLength"));
        Assertions.assertEquals(2, getIntField(mojo, "indentSize"));
    }

    /**
     * execute() should render detailed help for a selected goal without failure.
     *
     * @throws Exception
     *             the exception
     */
    @Test
    void executeWithDetailAndGoalFilterRunsSuccessfully() throws Exception {
        HelpMojo mojo = new HelpMojo();
        mojo.setLog(new SilentLog());
        setField(mojo, "detail", true);
        setField(mojo, "goal", "help");
        setField(mojo, "lineLength", 120);
        setField(mojo, "indentSize", 4);

        Assertions.assertDoesNotThrow(() -> mojo.execute());
    }

    /**
     * execute() should handle an unknown goal by producing no goal details but still completing.
     *
     * @throws Exception
     *             the exception
     */
    @Test
    void executeWithUnknownGoalRunsSuccessfully() throws Exception {
        HelpMojo mojo = new HelpMojo();
        mojo.setLog(new SilentLog());
        setField(mojo, "detail", true);
        setField(mojo, "goal", "unknown-goal");
        setField(mojo, "lineLength", 100);
        setField(mojo, "indentSize", 2);

        Assertions.assertDoesNotThrow(() -> mojo.execute());
    }

    /**
     * getSingleChild() should throw when the element is missing.
     *
     * @throws Exception
     *             the exception
     */
    @Test
    void getSingleChildThrowsWhenElementMissing() throws Exception {
        Document document = parse("<root><a>v</a></root>");

        MojoExecutionException exception = Assertions.assertThrows(MojoExecutionException.class,
                () -> invokeStatic("getSingleChild", new Class<?>[] { Node.class, String.class },
                        document.getDocumentElement(), "missing"));
        Assertions.assertTrue(exception.getMessage().contains("Could not find missing"));
    }

    /**
     * getSingleChild() should throw when multiple elements exist.
     *
     * @throws Exception
     *             the exception
     */
    @Test
    void getSingleChildThrowsWhenMultipleElementsExist() throws Exception {
        Document document = parse("<root><a>one</a><a>two</a></root>");

        MojoExecutionException exception = Assertions.assertThrows(MojoExecutionException.class,
                () -> invokeStatic("getSingleChild", new Class<?>[] { Node.class, String.class },
                        document.getDocumentElement(), "a"));
        Assertions.assertTrue(exception.getMessage().contains("Multiple a"));
    }

    /**
     * findSingleChild() should return null when no matching element exists.
     *
     * @throws Exception
     *             the exception
     */
    @Test
    void findSingleChildReturnsNullWhenElementMissing() throws Exception {
        Document document = parse("<root><a>v</a></root>");

        Object result = invokeStatic("findSingleChild", new Class<?>[] { Node.class, String.class },
                document.getDocumentElement(), "b");

        Assertions.assertNull(result);
    }

    /**
     * getPropertyFromExpression() should extract simple placeholders and reject other expressions.
     *
     * @throws Exception
     *             the exception
     */
    @Test
    void getPropertyFromExpressionHandlesSupportedAndUnsupportedExpressions() throws Exception {
        String extracted = (String) invokeStatic("getPropertyFromExpression", new Class<?>[] { String.class },
                "${directory.skip}");
        String nested = (String) invokeStatic("getPropertyFromExpression", new Class<?>[] { String.class },
                "${outer${inner}}");
        String nonPlaceholder = (String) invokeStatic("getPropertyFromExpression", new Class<?>[] { String.class },
                "literal-value");

        Assertions.assertEquals("directory.skip", extracted);
        Assertions.assertNull(nested);
        Assertions.assertNull(nonPlaceholder);
    }

    /**
     * toLines() should wrap long lines and normalize non-breaking spaces.
     *
     * @throws Exception
     *             the exception
     */
    @SuppressWarnings("unchecked")
    @Test
    void toLinesWrapsAndNormalizesSpecialWhitespace() throws Exception {
        List<String> lines = (List<String>) invokeStatic("toLines",
                new Class<?>[] { String.class, int.class, int.class, int.class },
                "\talpha\u00A0beta gamma delta epsilon", 1, 2, 14);

        Assertions.assertTrue(lines.size() > 1, "Expected wrapped output");
        Assertions.assertFalse(lines.stream().anyMatch(line -> line.contains("\u00A0")),
                "Non-breaking spaces should be normalized to regular spaces");
    }

    /**
     * Detailed help includes migration guidance for deprecated goals and parameters.
     */
    @Test
    void detailedHelpExplainsDeprecatedGoalAndParameter() throws Exception {
        HelpMojo mojo = new HelpMojo();
        setField(mojo, "detail", true);
        setField(mojo, "lineLength", 80);
        setField(mojo, "indentSize", 2);
        Element goal = parse("<mojo><goal>old</goal><deprecated>Use new.</deprecated>"
                + "<description>Find a directory.</description><parameters><parameter>"
                + "<name>path</name><description/><required>true</required>"
                + "<deprecated>Use property.</deprecated></parameter></parameters></mojo>").getDocumentElement();
        Method writeGoal = HelpMojo.class.getDeclaredMethod("writeGoal", StringBuilder.class, String.class,
                Element.class);
        writeGoal.setAccessible(true);
        StringBuilder output = new StringBuilder();
        writeGoal.invoke(mojo, output, "directory", goal);

        String help = output.toString();
        Assertions.assertTrue(help.contains("Deprecated. Use new."));
        Assertions.assertTrue(help.contains("Find a directory."));
        Assertions.assertTrue(help.contains("Deprecated. Use property."));
        Assertions.assertTrue(help.contains("Required: Yes"));
    }

    /**
     * Parse.
     *
     * @param xml
     *            the xml
     *
     * @return the document
     *
     * @throws Exception
     *             the exception
     */
    private static Document parse(String xml) throws Exception {
        return DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(new InputSource(new StringReader(xml)));
    }

    /**
     * Invoke static.
     *
     * @param methodName
     *            the method name
     * @param parameterTypes
     *            the parameter types
     * @param args
     *            the args
     *
     * @return the object
     *
     * @throws Exception
     *             the exception
     */
    private static Object invokeStatic(String methodName, Class<?>[] parameterTypes, Object... args) throws Exception {
        Method method = HelpMojo.class.getDeclaredMethod(methodName, parameterTypes);
        method.setAccessible(true);
        try {
            return method.invoke(null, args);
        } catch (InvocationTargetException e) {
            Throwable cause = e.getCause();
            if (cause instanceof Exception) {
                throw (Exception) cause;
            }
            throw new RuntimeException(cause);
        }
    }

    /**
     * Set field.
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
        Field field = HelpMojo.class.getDeclaredField(name);
        field.setAccessible(true);
        field.set(target, value);
    }

    /**
     * Get int field.
     *
     * @param target
     *            the target
     * @param name
     *            the name
     *
     * @return the int
     *
     * @throws Exception
     *             the exception
     */
    private static int getIntField(Object target, String name) throws Exception {
        Field field = HelpMojo.class.getDeclaredField(name);
        field.setAccessible(true);
        return field.getInt(target);
    }

}
