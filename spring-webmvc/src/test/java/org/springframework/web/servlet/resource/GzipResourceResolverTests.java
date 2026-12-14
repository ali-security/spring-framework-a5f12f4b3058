/*
 * Copyright 2002-2018 the original author or authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package org.springframework.web.servlet.resource;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import org.junit.Before;
import org.junit.BeforeClass;
import org.junit.Test;

import org.springframework.cache.Cache;
import org.springframework.cache.concurrent.ConcurrentMapCache;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;
import org.springframework.mock.web.test.MockHttpServletRequest;

import static org.junit.Assert.*;

/**
 * Unit tests for the deprecated {@link GzipResourceResolver}.
 */
@SuppressWarnings("deprecation")
public class GzipResourceResolverTests {

	private ResourceResolverChain resolver;

	private List<Resource> locations;

	private Cache cache;


	@BeforeClass
	public static void createGzippedResources() throws IOException {
		EncodedResourceResolverTests.createGzippedFile("/js/foo.js");
	}


	@Before
	public void setUp() {
		this.cache = new ConcurrentMapCache("resourceCache");

		List<ResourceResolver> resolvers = new ArrayList<>();
		resolvers.add(new CachingResourceResolver(this.cache));
		resolvers.add(new GzipResourceResolver());
		resolvers.add(new PathResourceResolver());
		this.resolver = new DefaultResourceResolverChain(resolvers);

		this.locations = new ArrayList<>();
		this.locations.add(new ClassPathResource("test/", getClass()));
	}


	@Test
	public void resolveGzipped() {
		String file = "js/foo.js";
		MockHttpServletRequest request = new MockHttpServletRequest("GET", "/js/foo.js");
		request.addHeader("Accept-Encoding", "gzip");
		Resource resolved = this.resolver.resolveResource(request, file, this.locations);

		assertTrue(resolved instanceof HttpResource);
		assertEquals(getResource(file + ".gz").getDescription(), resolved.getDescription());
		assertEquals(getResource(file).getFilename(), resolved.getFilename());
	}

	@Test  // gh-CVE-2026-22741
	public void resolveWithAcceptedContentCodingToken() {
		String file = "js/foo.js";
		for (String acceptEncoding : new String[] {"GZIP", " gzip ", "gzip;q=1.0", "deflate, gzip ; q=0.9", "gzip , br"}) {
			MockHttpServletRequest request = new MockHttpServletRequest("GET", "/js/foo.js");
			request.addHeader("Accept-Encoding", acceptEncoding);
			Resource resolved = this.resolver.resolveResource(request, file, this.locations);

			assertTrue(acceptEncoding, resolved instanceof HttpResource);
			assertEquals(acceptEncoding, getResource(file + ".gz").getDescription(), resolved.getDescription());
		}
	}

	@Test  // gh-CVE-2026-22741
	public void resolveWithContentCodingSubstringOnly() {
		String file = "js/foo.js";
		for (String acceptEncoding : new String[] {"x-gzip", "nogzip", "gzipped", "deflate;x=gzip", "identity, gzip-stream"}) {
			MockHttpServletRequest request = new MockHttpServletRequest("GET", "/js/foo.js");
			request.addHeader("Accept-Encoding", acceptEncoding);
			Resource resolved = this.resolver.resolveResource(request, file, this.locations);

			// The header merely contains "gzip" as a substring, it is not an accepted coding
			assertFalse(acceptEncoding, resolved instanceof HttpResource);
			assertEquals(acceptEncoding, getResource(file).getDescription(), resolved.getDescription());
		}
	}

	@Test  // gh-CVE-2026-22741
	public void cacheNotPoisonedByXGzip() {
		String file = "js/foo.js";

		// 1. An attacker sends "x-gzip", which contains "gzip" but is not the gzip coding.
		MockHttpServletRequest request = new MockHttpServletRequest("GET", "/js/foo.js");
		request.addHeader("Accept-Encoding", "x-gzip");
		Resource resolved = this.resolver.resolveResource(request, file, this.locations);

		assertFalse(resolved instanceof HttpResource);
		assertEquals(getResource(file).getDescription(), resolved.getDescription());

		// 2. A client that does not accept any encoding must not be served a cached .gz variant.
		request = new MockHttpServletRequest("GET", "/js/foo.js");
		Resource cached = this.resolver.resolveResource(request, file, this.locations);

		assertFalse(cached instanceof HttpResource);
		assertEquals(getResource(file).getDescription(), cached.getDescription());
	}


	private Resource getResource(String filePath) {
		return new ClassPathResource("test/" + filePath, getClass());
	}

}
