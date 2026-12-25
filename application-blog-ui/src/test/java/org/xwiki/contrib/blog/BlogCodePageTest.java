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

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.List;

import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.select.Elements;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.xwiki.localization.macro.internal.TranslationMacro;
import org.xwiki.model.reference.DocumentReference;
import org.xwiki.model.script.ModelScriptService;
import org.xwiki.rendering.configuration.ExtendedRenderingConfiguration;
import org.xwiki.rendering.internal.util.XWikiSyntaxEscaper;
import org.xwiki.rendering.macro.MacroCategoryManager;
import org.xwiki.rendering.script.RenderingScriptService;
import org.xwiki.rendering.syntax.Syntax;
import org.xwiki.test.annotation.ComponentList;
import org.xwiki.test.junit5.mockito.MockComponent;
import org.xwiki.test.page.HTML50ComponentList;
import org.xwiki.test.page.PageTest;
import org.xwiki.test.page.XWikiSyntax21ComponentList;

import com.xpn.xwiki.doc.XWikiDocument;
import com.xpn.xwiki.objects.BaseObject;
import com.xpn.xwiki.plugin.jodatime.JodaTimePlugin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Page test for the document {@code Blog.BlogCode}.
 *
 * @version $Id$
 */
@ComponentList({
    ModelScriptService.class,
    RenderingScriptService.class,
    TranslationMacro.class,
    XWikiSyntaxEscaper.class
})
@HTML50ComponentList
@XWikiSyntax21ComponentList
class BlogCodePageTest extends PageTest
{
    private static final DocumentReference BLOG_CLASS_REFERENCE = new DocumentReference("xwiki", "Blog", "BlogClass");

    private static final String BLOG_PAGE_NAME = "Blog]] [[Other]] [[X";

    private static final String WIKI = "xwiki";

    private static final String BLOG = "Blog";

    private static final String BLOG_POST_CLASS = "Blog.BlogPostClass";

    private static final DocumentReference POST_REFERENCE = new DocumentReference(WIKI, BLOG, "Post");

    /**
     * A text made of characters that have a meaning in HTML or in wiki syntax, including the end of an HTML macro.
     */
    private static final String SPECIAL_TEXT = "Fish & \"Chips\" l'été <b>bold</b> **x** {{/html}}";

    @MockComponent
    private ExtendedRenderingConfiguration extendedRenderingConfiguration;

    @MockComponent
    private MacroCategoryManager macroCategoryManager;

    @BeforeEach
    void setUp() throws Exception
    {
        this.xwiki.getPluginManager().addPlugin("jodatime", JodaTimePlugin.class.getName(), this.context);

        loadPage(BLOG_CLASS_REFERENCE);
        loadPage(new DocumentReference("xwiki", "Blog", "BlogParameters"));
        loadPage(new DocumentReference("xwiki", "Blog", "BlogCode"));
        loadPage(new DocumentReference(WIKI, BLOG, "CreatePost"));
        loadPage(new DocumentReference(WIKI, BLOG, "BlogPostClass"));
        loadPage(new DocumentReference(WIKI, BLOG, "CategoryClass"));
    }

    @ParameterizedTest
    @CsvSource({ "weekly, week, 15", "monthly, month, 4" })
    void displayNavigationLinksWithSpecialCharactersInPageName(String displayType, String period, String number)
        throws Exception
    {
        FeedFixture.registerBlogScriptService(this.componentManager);
        BlogPostQueryFixture queries = new BlogPostQueryFixture(this.componentManager);
        createDatedPost(queries, "OlderPost", LocalDateTime.of(2015, 3, 4, 12, 0));
        createDatedPost(queries, "NewerPost", LocalDateTime.of(2015, 5, 13, 12, 0));
        this.request.put("year", "2015");
        this.request.put(period, number);

        // In another space, the posts would be those of the blog found by a query, which is not simulated.
        DocumentReference blogReference = new DocumentReference(WIKI, BLOG, BLOG_PAGE_NAME);
        XWikiDocument blogDocument = new XWikiDocument(blogReference);
        blogDocument.setSyntax(Syntax.XWIKI_2_1);
        blogDocument.setContent("{{include reference=\"Blog.BlogCode\"/}}\n\n"
            + "{{velocity}}#getBlogEntries($doc $entries)#displayNavigationLinks($doc){{/velocity}}");
        BaseObject blogObject = blogDocument.newXObject(BLOG_CLASS_REFERENCE, this.context);
        blogObject.setStringValue("displayType", displayType);
        this.xwiki.saveDocument(blogDocument, this.context);

        this.context.setDoc(blogDocument);
        Document document = renderHTMLPage(blogDocument);

        Elements links = document.select(".pagingLinks a");
        assertEquals(2, links.size(), document.html());
        for (Element link : links) {
            assertEquals(BLOG_PAGE_NAME, link.attr("href"));
        }
    }

    /**
     * The blog has two posts, published on 4 March 2015 (week 10) and on 13 May 2015 (week 20). The whole year 2015
     * belongs to the ISO weeks of 2015, so the requested week doesn't depend on the day when the test is run.
     */
    @ParameterizedTest
    @CsvSource({
        // Before the first post.
        "monthly, month, 2, next",
        "weekly, week, 9, next",
        // The period of the first post.
        "monthly, month, 3, next",
        "weekly, week, 10, next",
        // The period of the last post.
        "monthly, month, 5, previous",
        "weekly, week, 20, previous",
        // After the last post.
        "monthly, month, 6, previous",
        "weekly, week, 21, previous"
    })
    void printBlogLinksOnlyToPeriodsWithOlderOrNewerPosts(String displayType, String period, String number,
        String expectedLinks) throws Exception
    {
        BlogPostQueryFixture queries = new BlogPostQueryFixture(this.componentManager);
        createDatedPost(queries, "FirstPost", LocalDateTime.of(2015, 3, 4, 12, 0));
        createDatedPost(queries, "LastPost", LocalDateTime.of(2015, 5, 13, 12, 0));
        this.request.put("year", "2015");
        this.request.put(period, number);

        assertEquals(expectedLinks, getNavigationLinks(displayType), String.format(
            "Wrong navigation links on a %s blog with posts from 4 March (week 10) to 13 May 2015 (week 20), for %s %s",
            displayType, period, number));
    }

    @ParameterizedTest
    @ValueSource(strings = { "weekly", "monthly" })
    void printBlogWithoutPostsHasNoNavigationLinks(String displayType) throws Exception
    {
        new BlogPostQueryFixture(this.componentManager);

        assertEquals("", getNavigationLinks(displayType),
            String.format("Wrong navigation links on a %s blog without posts", displayType));
    }

    /**
     * The same posts as in {@link #printBlogLinksOnlyToPeriodsWithOlderOrNewerPosts}, for a period between them.
     */
    @ParameterizedTest
    @CsvSource({
        "monthly, month, 4",
        "weekly, week, 15"
    })
    void printBlogLinksToBothPeriodsBetweenPosts(String displayType, String period, String number) throws Exception
    {
        BlogPostQueryFixture queries = new BlogPostQueryFixture(this.componentManager);
        createDatedPost(queries, "FirstPost", LocalDateTime.of(2015, 3, 4, 12, 0));
        createDatedPost(queries, "LastPost", LocalDateTime.of(2015, 5, 13, 12, 0));
        this.request.put("year", "2015");
        this.request.put(period, number);

        assertEquals("previous, next", getNavigationLinks(displayType));
    }

    /**
     * The posts are in the periods just before and just after the displayed one. The whole year 2015 belongs to the ISO
     * weeks of 2015, so the requested week doesn't depend on the day when the test is run.
     */
    @ParameterizedTest
    @CsvSource({
        "monthly, month, 4, 2015-03-04, 2015-05-13, year=2015&month=3, year=2015&month=5",
        "monthly, month, 1, 2014-12-10, 2015-02-11, year=2014&month=12, year=2015&month=2",
        "monthly, month, 12, 2015-11-11, 2016-01-13, year=2015&month=11, year=2016&month=1",
        "weekly, week, 15, 2015-04-01, 2015-04-15, year=2015&week=14, year=2015&week=16",
        "weekly, week, 1, 2014-12-24, 2015-01-07, year=2014&week=52, year=2015&week=2",
        "weekly, week, 53, 2015-12-23, 2016-01-06, year=2015&week=52, year=2016&week=1"
    })
    void printBlogLinksToThePreviousAndNextPeriods(String displayType, String period, String number,
        LocalDate olderDate, LocalDate newerDate, String expectedPrevious, String expectedNext) throws Exception
    {
        BlogPostQueryFixture queries = new BlogPostQueryFixture(this.componentManager);
        createDatedPost(queries, "OlderPost", olderDate.atTime(12, 0));
        createDatedPost(queries, "NewerPost", newerDate.atTime(12, 0));
        this.request.put("year", "2015");
        this.request.put(period, number);

        Document html = renderBlog(displayType);

        // Without a wiki model, the query string of a link is not in its address but in an attribute of its own.
        String queryStringAttribute = "data-xwiki-translated-attribute-querystring";
        assertEquals(expectedPrevious, html.select(".prevPage a").attr(queryStringAttribute), html.html());
        assertEquals(expectedNext, html.select(".nextPage a").attr(queryStringAttribute), html.html());
    }

    /**
     * The container of the links has a top border, which would be displayed as a line below an empty blog.
     */
    @ParameterizedTest
    @ValueSource(strings = { "weekly", "monthly" })
    void printBlogWithoutPostsHasNoNavigationArea(String displayType) throws Exception
    {
        new BlogPostQueryFixture(this.componentManager);

        Document html = renderBlog(displayType);

        assertEquals(0, html.select(".pagingLinks").size(), html.html());
    }

    /**
     * The separator is between the two links, so it is not displayed next to a single one.
     */
    @ParameterizedTest
    @CsvSource({
        "monthly, month, 3, false",
        "monthly, month, 4, true",
        "monthly, month, 5, false",
        "weekly, week, 10, false",
        "weekly, week, 15, true",
        "weekly, week, 20, false"
    })
    void printBlogSeparatesOnlyTwoNavigationLinks(String displayType, String period, String number,
        boolean separated) throws Exception
    {
        BlogPostQueryFixture queries = new BlogPostQueryFixture(this.componentManager);
        createDatedPost(queries, "FirstPost", LocalDateTime.of(2015, 3, 4, 12, 0));
        createDatedPost(queries, "LastPost", LocalDateTime.of(2015, 5, 13, 12, 0));
        this.request.put("year", "2015");
        this.request.put(period, number);

        Document html = renderBlog(displayType);

        assertEquals(separated, html.select(".pagingLinks").text().contains("|"), html.html());
    }

    @ParameterizedTest
    @CsvSource({ "true, true", "true, false", "false, true", "false, false" })
    void displayEntryTitleWithSpecialCharacters(boolean insideHTML, boolean listed) throws Exception
    {
        XWikiDocument postDocument = createPost();

        XWikiDocument document = postDocument;
        if (listed) {
            document = new XWikiDocument(new DocumentReference(WIKI, BLOG, "Listing"));
        }
        document.setSyntax(Syntax.XWIKI_2_1);
        document.setContent(getContent(insideHTML,
            "#set ($postDoc = $xwiki.getDocument('Blog.Post'))#displayEntryTitle($postDoc $postDoc.getObject('"
                + BLOG_POST_CLASS + "'))"));
        this.xwiki.saveDocument(document, this.context);

        this.context.setDoc(document);
        Document html = renderHTMLPage(document);

        Elements titles = html.select(".entry-title");
        assertEquals(1, titles.size(), html.html());
        Element title = titles.first();
        assertTrue(title.select("b, strong").isEmpty(), title.html());
        if (listed) {
            Elements links = title.select("a");
            assertEquals(1, links.size(), title.html());
            assertEquals(SPECIAL_TEXT, links.first().text());
            assertEquals(this.xwiki.getURL(POST_REFERENCE, "view", this.context), links.first().attr("href"));
        } else {
            assertEquals(SPECIAL_TEXT, title.text());
        }
    }

    @ParameterizedTest
    @ValueSource(booleans = { true, false })
    void listCategoriesWithSpecialCharacters(boolean insideHTML) throws Exception
    {
        DocumentReference categoryReference = new DocumentReference(WIKI, Arrays.asList(BLOG, "Categories"), "Food");
        XWikiDocument categoryDocument = new XWikiDocument(categoryReference);
        BaseObject categoryObject =
            categoryDocument.newXObject(new DocumentReference(WIKI, BLOG, "CategoryClass"), this.context);
        categoryObject.setStringValue("name", SPECIAL_TEXT);
        this.xwiki.saveDocument(categoryDocument, this.context);
        createPost();

        XWikiDocument document = new XWikiDocument(new DocumentReference(WIKI, BLOG, "Listing"));
        document.setSyntax(Syntax.XWIKI_2_1);
        document.setContent(getContent(insideHTML,
            "#listCategories($xwiki.getDocument('Blog.Post').getObject('" + BLOG_POST_CLASS + "'))"));
        this.xwiki.saveDocument(document, this.context);

        this.context.setDoc(document);
        Document html = renderHTMLPage(document);

        Elements links = html.select("a[rel=tag]");
        assertEquals(1, links.size(), html.html());
        Element link = links.first();
        assertTrue(link.select("b, strong").isEmpty(), link.html());
        assertEquals(SPECIAL_TEXT, link.text());
        assertEquals(this.xwiki.getURL(categoryReference, "view", this.context), link.attr("href"));
    }

    @Test
    void getBlogCategoriesLocationKeepsThePostsLocationOfTheCaller() throws Exception
    {
        FeedFixture.registerBlogScriptService(this.componentManager);
        createBlog(BLOG, "Blog.Categories");

        assertEquals("Posts: Blog, categories: Blog.Categories", renderText(
            "#getBlogPostsLocation('Blog' $postsLocation)\n"
                + "#getBlogCategoriesLocation('Blog' $categoriesLocation)\n"
                + "Posts: $!postsLocation, categories: $!categoriesLocation"));
    }

    @Test
    void getBlogCategoriesLocationReplacesThePreviousValueOfItsOutputVariable() throws Exception
    {
        FeedFixture.registerBlogScriptService(this.componentManager);
        createBlog(BLOG, "Blog.Categories");
        createBlog("Travel", "Travel.Topics");

        assertEquals("Blog: Blog.Categories, Travel: Travel.Topics", renderText(
            "#getBlogCategoriesLocation('Blog' $categoriesLocation)\n"
                + "#set ($blogCategoriesLocation = $categoriesLocation)\n"
                + "#getBlogCategoriesLocation('Travel' $categoriesLocation)\n"
                + "Blog: $!blogCategoriesLocation, Travel: $!categoriesLocation"));
    }

    private void createBlog(String space, String categoriesLocation) throws Exception
    {
        XWikiDocument blogDocument = new XWikiDocument(new DocumentReference(WIKI, space, "WebHome"));
        BaseObject blogObject = blogDocument.newXObject(BLOG_CLASS_REFERENCE, this.context);
        blogObject.setStringValue("categoriesLocation", categoriesLocation);
        this.xwiki.saveDocument(blogDocument, this.context);
    }

    private void createDatedPost(BlogPostQueryFixture queries, String name, LocalDateTime date) throws Exception
    {
        Date publishDate = Date.from(date.atZone(ZoneId.systemDefault()).toInstant());
        XWikiDocument postDocument = new XWikiDocument(new DocumentReference(WIKI, "Travel", name));
        BaseObject postObject =
            postDocument.newXObject(new DocumentReference(WIKI, BLOG, "BlogPostClass"), this.context);
        postObject.setDateValue("publishDate", publishDate);
        postObject.setStringListValue("category", Collections.emptyList());
        this.xwiki.saveDocument(postDocument, this.context);
        queries.addPost("Travel." + name, publishDate);
    }

    /**
     * @param displayType how the posts of the blog are split into pages, e.g. {@code monthly}
     * @return the links displayed below the posts of the blog: {@code previous}, {@code next}, both separated by a
     *     comma, or an empty string
     */
    private String getNavigationLinks(String displayType) throws Exception
    {
        Document html = renderBlog(displayType);
        List<String> links = new ArrayList<>();
        if (!html.select(".prevPage a").isEmpty()) {
            links.add("previous");
        }
        if (!html.select(".nextPage a").isEmpty()) {
            links.add("next");
        }
        return String.join(", ", links);
    }

    /**
     * @param displayType how the posts of the blog are split into pages, e.g. {@code monthly}
     * @return the page of the blog
     */
    private Document renderBlog(String displayType) throws Exception
    {
        FeedFixture.registerBlogScriptService(this.componentManager);
        XWikiDocument blogDocument = new XWikiDocument(new DocumentReference(WIKI, "Travel", "WebHome"));
        blogDocument.setSyntax(Syntax.XWIKI_2_1);
        blogDocument.setContent(getContent(false, "#printBlog($doc)"));
        BaseObject blogObject = blogDocument.newXObject(BLOG_CLASS_REFERENCE, this.context);
        blogObject.setStringValue("displayType", displayType);
        this.xwiki.saveDocument(blogDocument, this.context);

        this.context.setDoc(blogDocument);
        Document html = renderHTMLPage(blogDocument);

        // Make sure that the blog is displayed, because the absence of links is expected in some cases.
        assertEquals(1, html.select(".hfeed.index").size(), html.html());
        return html;
    }

    /**
     * @param script the Velocity script of a page including {@code Blog.BlogCode}
     * @return the text displayed by that page
     */
    private String renderText(String script) throws Exception
    {
        XWikiDocument document = new XWikiDocument(new DocumentReference(WIKI, "Sandbox", "Caller"));
        document.setSyntax(Syntax.XWIKI_2_1);
        document.setContent(getContent(false, script));
        this.xwiki.saveDocument(document, this.context);

        this.context.setDoc(document);
        return renderHTMLPage(document).body().text();
    }

    private XWikiDocument createPost() throws Exception
    {
        XWikiDocument postDocument = new XWikiDocument(POST_REFERENCE);
        BaseObject postObject =
            postDocument.newXObject(new DocumentReference(WIKI, BLOG, "BlogPostClass"), this.context);
        postObject.setStringValue("title", SPECIAL_TEXT);
        postObject.setStringListValue("category", Collections.singletonList("Blog.Categories.Food"));
        this.xwiki.saveDocument(postDocument, this.context);
        return this.xwiki.getDocument(POST_REFERENCE, this.context);
    }

    /**
     * @param insideHTML whether the macro is called inside an HTML macro that renders wiki syntax, as the image
     *     layout and the weekly and monthly displays of a blog do
     * @param macroCall the call of the Velocity macro to test
     * @return the content of a page calling the given Velocity macro
     */
    private String getContent(boolean insideHTML, String macroCall)
    {
        String call = macroCall;
        if (insideHTML) {
            call = "{{html clean=\"false\" wiki=\"true\"}}\n" + macroCall + "\n{{/html}}";
        }
        return "{{include reference=\"Blog.BlogCode\"/}}\n\n{{velocity}}\n" + call + "\n{{/velocity}}";
    }
}
