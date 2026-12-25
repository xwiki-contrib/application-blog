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

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.mockito.Answers;
import org.xwiki.query.internal.ScriptQuery;
import org.xwiki.query.script.QueryManagerScriptService;
import org.xwiki.script.service.ScriptService;
import org.xwiki.test.mockito.MockitoComponentManager;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Simulates, in a page test, the HQL queries that select blog posts ({@code $services.query.hql}). A page test has no
 * database, so only the parts of a query that depend on the publish date are interpreted: the comparisons of
 * {@code publishDate.value} with a quoted date or with a named parameter, the order, the limit and the offset. All the
 * posts are considered to match the other conditions. The queries that don't use the publish date return no result.
 *
 * @version $Id$
 */
final class BlogPostQueryFixture
{
    private static final String PUBLISH_DATE = "publishDate.value";

    private static final Pattern DATE_COMPARISON =
        Pattern.compile("publishDate\\.value\\s*(<=|>=|<|>)\\s*(?:'([^']*)'|:(\\w+))");

    /**
     * The full names of the posts, by publish date. The dates start with {@code yyyy-MM-dd}, so their alphabetical
     * order is their chronological order.
     */
    private final TreeMap<String, String> posts = new TreeMap<>();

    /**
     * @param componentManager the component manager of the test, in which the query script service is registered
     * @throws Exception in case of errors
     */
    BlogPostQueryFixture(MockitoComponentManager componentManager) throws Exception
    {
        QueryManagerScriptService queryService = mock(QueryManagerScriptService.class);
        when(queryService.hql(anyString())).thenAnswer(invocation -> createQuery(invocation.getArgument(0)));
        componentManager.registerComponent(ScriptService.class, "query", queryService);
    }

    /**
     * @param fullName the full name of the page of the post
     * @param publishDate the publish date of the post
     */
    void addPost(String fullName, Date publishDate)
    {
        this.posts.put(format(publishDate), fullName);
    }

    private ScriptQuery createQuery(String statement)
    {
        Map<String, Object> parameters = new HashMap<>();
        // The limit, then the offset.
        int[] range = { Integer.MAX_VALUE, 0 };
        ScriptQuery query = mock(ScriptQuery.class, Answers.RETURNS_SELF);
        when(query.bindValue(anyString(), any())).thenAnswer(invocation -> {
            parameters.put(invocation.getArgument(0), invocation.getArgument(1));
            return query;
        });
        when(query.setLimit(anyInt())).thenAnswer(invocation -> {
            range[0] = invocation.getArgument(0);
            return query;
        });
        when(query.setOffset(anyInt())).thenAnswer(invocation -> {
            range[1] = invocation.getArgument(0);
            return query;
        });
        when(query.count()).thenAnswer(invocation -> (long) getPosts(statement, parameters).size());
        try {
            when(query.execute()).thenAnswer(invocation -> {
                List<String> result = getPosts(statement, parameters);
                int start = Math.min(range[1], result.size());
                return new ArrayList<>(result.subList(start, start + Math.min(range[0], result.size() - start)));
            });
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
        return query;
    }

    private List<String> getPosts(String statement, Map<String, Object> parameters)
    {
        List<String> result = new ArrayList<>();
        if (statement.contains(PUBLISH_DATE)) {
            this.posts.forEach((date, fullName) -> {
                if (matches(date, statement, parameters)) {
                    result.add(fullName);
                }
            });
            if (statement.matches("(?s).*order by publishDate\\.value desc.*")) {
                Collections.reverse(result);
            }
        }
        return result;
    }

    private boolean matches(String date, String statement, Map<String, Object> parameters)
    {
        Matcher matcher = DATE_COMPARISON.matcher(statement);
        while (matcher.find()) {
            String limit = matcher.group(2) != null ? matcher.group(2) : format(parameters.get(matcher.group(3)));
            int order = date.compareTo(limit);
            String operator = matcher.group(1);
            boolean accepted = operator.startsWith("<") ? order < 0 : order > 0;
            if (!accepted && !(order == 0 && operator.endsWith("="))) {
                return false;
            }
        }
        return true;
    }

    private static String format(Object date)
    {
        return date instanceof Date ? new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(date) : String.valueOf(date);
    }
}
