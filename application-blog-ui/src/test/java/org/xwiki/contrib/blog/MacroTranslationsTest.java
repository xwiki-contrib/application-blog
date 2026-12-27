/*
 * See the NOTICE file distributed with this work for additional
 * information regarding copyright ownership.
 *
 * This is free software; you can redistribute it and/or modify it
 * under the terms of the GNU Lesser General Public License as
 * published by the Free Software Foundation; either version 2.1 of
 * the License, or (at your option) any later version.
 *
 * This software is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the GNU
 * Lesser General Public License for more details.
 *
 * You should have received a copy of the GNU Lesser General Public
 * License along with this software; if not, write to the Free
 * Software Foundation, Inc., 51 Franklin St, Fifth Floor, Boston, MA
 * 02110-1301 USA, or see the FSF site: http://www.fsf.org.
 */
package org.xwiki.contrib.blog;

import java.io.StringReader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.TreeMap;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.xpath.XPathFactory;

import org.apache.commons.lang3.StringUtils;
import org.junit.jupiter.api.Test;
import org.w3c.dom.Document;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

/**
 * Checks the translations of the rendering macros that are defined in the wiki pages of the blog application.
 *
 * @version $Id$
 */
class MacroTranslationsTest
{
    private static final Path PAGES = Paths.get("src/main/resources");

    /**
     * The title suggested for a dashboard gadget is the translation of {@code rendering.macro.<macro id>.name}, and the
     * key itself is displayed when it has no translation.
     */
    @Test
    void everyMacroHasATranslatedNameForItsGadgetTitle() throws Exception
    {
        Properties translations = new Properties();
        translations.load(new StringReader(
            evaluate("/xwikidoc/content", parse(PAGES.resolve("Blog/Translations.xml")))));

        Map<String, String> macroNames = getMacroNames();
        assertFalse(macroNames.isEmpty(), "No wiki page defining a macro was found in " + PAGES);

        String rawTitles = macroNames.entrySet().stream()
            .filter(macro -> StringUtils.isBlank(translations.getProperty(getNameKey(macro.getKey()))))
            .map(macro -> String.format("%n  %s, for the macro \"%s\"", getNameKey(macro.getKey()), macro.getValue()))
            .collect(Collectors.joining());
        assertEquals("", rawTitles, "Dashboard gadgets get a raw translation key as title, because Blog.Translations "
            + "does not define these keys");
    }

    private String getNameKey(String macroId)
    {
        return String.format("rendering.macro.%s.name", macroId);
    }

    /**
     * @return the name of each macro defined in a wiki page, by macro id
     */
    private Map<String, String> getMacroNames() throws Exception
    {
        List<Path> pages;
        try (Stream<Path> files = Files.walk(PAGES)) {
            pages = files.filter(file -> file.toString().endsWith(".xml")).collect(Collectors.toList());
        }

        Map<String, String> macroNames = new TreeMap<>();
        for (Path page : pages) {
            Document document = parse(page);
            String macroProperty = "/xwikidoc/object[className = 'XWiki.WikiMacroClass']/property/";
            String macroId = evaluate(macroProperty + "id", document);
            if (!macroId.isEmpty()) {
                macroNames.put(macroId, evaluate(macroProperty + "name", document));
            }
        }
        return macroNames;
    }

    private Document parse(Path page) throws Exception
    {
        return DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(page.toFile());
    }

    private String evaluate(String xpath, Document document) throws Exception
    {
        return XPathFactory.newInstance().newXPath().evaluate(xpath, document);
    }
}
