/*
 * #%L
 * Bitrepository Access
 * %%
 * Copyright (C) 2010 - 2026 The Royal Danish Library and The State Archives, Denmark
 * %%
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Lesser General Public License as
 * published by the Free Software Foundation, either version 2.1 of the
 * License, or (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Lesser Public License for more details.
 *
 * You should have received a copy of the GNU General Lesser Public
 * License along with this program.  If not, see
 * <http://www.gnu.org/licenses/lgpl-2.1.html>.
 * #L%
 */
package org.bitrepository.access;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.stream.Collectors;

public class ContributorQueryUtils {

    /**
     * Used to create the contributor queries in case none are defined.
     *
     * @param contributorIDs The collection of contributor IDs to create ContributorQueries for
     * @return One query per contributor, in the iteration order of <code>contributorIDs</code>, requesting all results
     * from all the defined contributors.
     */
    public static List<ContributorQuery> createFullContributorQuery(Collection<String> contributorIDs) {
        return contributorIDs.stream()
                .map(contributor -> new ContributorQuery(contributor, null, (Instant) null, null))
                .toList();
    }

    /**
     * Extracts the collection of ContributorIDs from the ContributorQueries.
     *
     * @param queries The contributor queries to extract the ContributorIDs from
     * @return The collection of distinct ContributorIDs in the supplied queries
     */
    public static Collection<String> getContributors(List<? extends ContributorQuery> queries) {
        return queries.stream()
                .map(ContributorQuery::getComponentID)
                .collect(Collectors.toSet());
    }
}
