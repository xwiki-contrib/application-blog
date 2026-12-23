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

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Answers;
import org.xwiki.contrib.blog.script.BlogScriptService;
import org.xwiki.csrf.script.CSRFTokenScriptService;
import org.xwiki.model.reference.DocumentReference;
import org.xwiki.model.reference.EntityReference;
import org.xwiki.model.script.ModelScriptService;
import org.xwiki.query.internal.ScriptQuery;
import org.xwiki.query.script.QueryManagerScriptService;
import org.xwiki.rendering.configuration.ExtendedRenderingConfiguration;
import org.xwiki.rendering.internal.macro.velocity.filter.NoneVelocityMacroFilter;
import org.xwiki.rendering.internal.util.XWikiSyntaxEscaper;
import org.xwiki.rendering.macro.MacroCategoryManager;
import org.xwiki.rendering.script.RenderingScriptService;
import org.xwiki.script.service.ScriptService;
import org.xwiki.security.SecurityConfiguration;
import org.xwiki.security.authorization.Right;
import org.xwiki.security.authorization.script.SecurityAuthorizationScriptService;
import org.xwiki.security.authorization.script.internal.RightConverter;
import org.xwiki.security.script.SecurityScriptService;
import org.xwiki.test.annotation.ComponentList;
import org.xwiki.test.junit5.mockito.MockComponent;
import org.xwiki.test.page.HTML50ComponentList;
import org.xwiki.test.page.PageTest;
import org.xwiki.test.page.XWikiSyntax21ComponentList;
import org.xwiki.user.CurrentUserReference;
import org.xwiki.user.UserReferenceResolver;

import com.xpn.xwiki.doc.XWikiDocument;
import com.xpn.xwiki.plugin.jodatime.JodaTimePlugin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.xwiki.contrib.blog.FeedFixture.BLOG;
import static org.xwiki.contrib.blog.FeedFixture.WIKI;

/**
 * Page test for the document {@code Blog.ManageCategories}, the page where the blog categories are managed.
 *
 * @version $Id$
 */
@ComponentList({
    ModelScriptService.class,
    NoneVelocityMacroFilter.class,
    RenderingScriptService.class,
    RightConverter.class,
    SecurityAuthorizationScriptService.class,
    SecurityScriptService.class,
    XWikiSyntaxEscaper.class
})
@HTML50ComponentList
@XWikiSyntax21ComponentList
class ManageCategoriesPageTest extends PageTest
{
    private static final String CATEGORIES = "Categories";

    private static final String FORM_TOKEN = "token";

    private static final DocumentReference CATEGORY_CLASS = new DocumentReference(WIKI, BLOG, "CategoryClass");

    private static final DocumentReference MANAGE_CATEGORIES = new DocumentReference(WIKI, BLOG, "ManageCategories");

    @MockComponent
    private ExtendedRenderingConfiguration extendedRenderingConfiguration;

    @MockComponent
    private MacroCategoryManager macroCategoryManager;

    @MockComponent
    private SecurityConfiguration securityConfiguration;

    /**
     * Used when a script saves a page.
     */
    @MockComponent
    private UserReferenceResolver<CurrentUserReference> currentUserReferenceResolver;

    private QueryManagerScriptService queryService;

    private FeedFixture fixture;

    @BeforeEach
    void setUp() throws Exception
    {
        this.xwiki.getPluginManager().addPlugin("jodatime", JodaTimePlugin.class.getName(), this.context);
        FeedFixture.registerBlogScriptService(this.componentManager);
        FeedFixture.registerEmptyQueryService(this.componentManager);
        this.queryService = this.componentManager.getInstance(ScriptService.class, "query");
        CSRFTokenScriptService csrf = mock(CSRFTokenScriptService.class);
        when(csrf.isTokenValid(FORM_TOKEN)).thenReturn(true);
        this.componentManager.registerComponent(ScriptService.class, "csrf", csrf);
        when(this.oldcore.getMockContextualAuthorizationManager().hasAccess(any(Right.class),
            any(EntityReference.class))).thenReturn(true);
        when(this.oldcore.getMockAuthorizationManager().hasAccess(any(Right.class), any(),
            any(EntityReference.class))).thenReturn(true);
        when(this.oldcore.getMockRightService().hasAccessLevel(any(), any(), any(), any())).thenReturn(true);

        loadPage(new DocumentReference(WIKI, BLOG, "BlogClass"));
        loadPage(CATEGORY_CLASS);
        loadPage(new DocumentReference(WIKI, BLOG, "BlogParameters"));
        loadPage(new DocumentReference(WIKI, BLOG, "BlogCode"));
        loadPage(new DocumentReference(WIKI, BLOG, "CategoriesCode"));
        loadPage(MANAGE_CATEGORIES);
        this.fixture = new FeedFixture(this.xwiki, this.context);
    }

    @Test
    void deleteCategoryWithoutParentMovesSubcategoriesToTheCategoriesHome() throws Exception
    {
        assertSubcategoryIsMoved(Arrays.asList(BLOG, CATEGORIES),
            new DocumentReference(WIKI, Arrays.asList(BLOG, CATEGORIES), "WebHome"));
    }

    /**
     * The categories of a blog that has its own categories are displayed under the categories home of that blog.
     */
    @Test
    void deleteCategoryWithoutParentOfAnotherBlogMovesSubcategoriesToItsOwnCategoriesHome() throws Exception
    {
        assertSubcategoryIsMoved(Arrays.asList("OtherBlog", CATEGORIES),
            new DocumentReference(WIKI, Arrays.asList("OtherBlog", CATEGORIES), "WebHome"));
    }

    /**
     * Legacy categories are located directly in the default blog space, and their home page is {@code Blog.Categories}.
     */
    @Test
    void deleteLegacyCategoryWithoutParentMovesSubcategoriesToTheLegacyCategoriesHome() throws Exception
    {
        BlogScriptService blogService = this.componentManager.getInstance(ScriptService.class, "blog");
        when(blogService.hasLegacyCategoryAssignments()).thenReturn(true);

        assertSubcategoryIsMoved(Collections.singletonList(BLOG), new DocumentReference(WIKI, BLOG, CATEGORIES));
    }

    private void assertSubcategoryIsMoved(List<String> categoriesSpace, DocumentReference expectedParent)
        throws Exception
    {
        String categoriesPrefix = String.join(".", categoriesSpace) + ".";
        DocumentReference deleted = new DocumentReference(WIKI, categoriesSpace, "Deleted");
        DocumentReference child = new DocumentReference(WIKI, categoriesSpace, "Child");
        createCategory(deleted, "");
        createCategory(child, categoriesPrefix + "Deleted");
        // The query looking for the subcategories of the deleted category.
        ScriptQuery subcategoriesQuery = mock(ScriptQuery.class, Answers.RETURNS_SELF);
        when(subcategoriesQuery.execute()).thenReturn(Collections.singletonList(categoriesPrefix + "Child"));
        when(this.queryService.hql(contains("doc.parent = :category"))).thenReturn(subcategoriesQuery);

        this.request.put("xaction", "delete");
        this.request.put("category", categoriesPrefix + "Deleted");
        this.request.put("form_token", FORM_TOKEN);
        XWikiDocument manageCategories = this.xwiki.getDocument(MANAGE_CATEGORIES, this.context);
        this.context.setDoc(manageCategories);
        String output = manageCategories.getRenderedContent(this.context);

        assertTrue(this.xwiki.getDocument(deleted, this.context).isNew(), "The category was not deleted: " + output);
        assertEquals(expectedParent, this.xwiki.getDocument(child, this.context).getParentReference(),
            "Wrong parent for the subcategory of the deleted category");
    }

    private void createCategory(DocumentReference reference, String parent) throws Exception
    {
        XWikiDocument category = this.fixture.getDocument(reference);
        category.setParent(parent);
        category.newXObject(CATEGORY_CLASS, this.context).setStringValue("name", reference.getName());
        this.fixture.save(category);
    }
}
