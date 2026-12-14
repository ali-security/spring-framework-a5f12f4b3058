/*
 * Copyright 2002-2016 the original author or authors.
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

package org.springframework.web.servlet.mvc.method.annotation;

import java.util.HashMap;
import java.util.Map;

import org.junit.Before;
import org.junit.Test;

import org.springframework.beans.PropertyAccessor;
import org.springframework.mock.web.test.MockHttpServletRequest;
import org.springframework.tests.sample.beans.TestBean;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.web.bind.ServletRequestDataBinder;
import org.springframework.web.bind.WebDataBinder;
import org.springframework.web.servlet.HandlerMapping;

import static org.junit.Assert.*;

/**
 * Test fixture for {@link ExtendedServletRequestDataBinder}.
 *
 * @author Rossen Stoyanchev
 */
public class ExtendedServletRequestDataBinderTests {

	private MockHttpServletRequest request;

	@Before
	public void setup() {
		this.request = new MockHttpServletRequest();
	}

	@Test
	public void createBinder() throws Exception {
		Map<String, String> uriTemplateVars = new HashMap<>();
		uriTemplateVars.put("name", "nameValue");
		uriTemplateVars.put("age", "25");
		request.setAttribute(HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE, uriTemplateVars);

		TestBean target = new TestBean();
		WebDataBinder binder = new ExtendedServletRequestDataBinder(target, "");
		((ServletRequestDataBinder) binder).bind(request);

		assertEquals("nameValue", target.getName());
		assertEquals(25, target.getAge());
	}

	@Test
	public void uriTemplateVarAndRequestParam() throws Exception {
		request.addParameter("age", "35");

		Map<String, String> uriTemplateVars = new HashMap<>();
		uriTemplateVars.put("name", "nameValue");
		uriTemplateVars.put("age", "25");
		request.setAttribute(HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE, uriTemplateVars);

		TestBean target = new TestBean();
		WebDataBinder binder = new ExtendedServletRequestDataBinder(target, "");
		((ServletRequestDataBinder) binder).bind(request);

		assertEquals("nameValue", target.getName());
		assertEquals(35, target.getAge());
	}

	@Test
	public void noUriTemplateVars() throws Exception {
		TestBean target = new TestBean();
		WebDataBinder binder = new ExtendedServletRequestDataBinder(target, "");
		((ServletRequestDataBinder) binder).bind(request);

		assertEquals(null, target.getName());
		assertEquals(0, target.getAge());
	}

	@Test
	public void classLoaderPathsAreNotBound() throws Exception {
		request.addParameter("name", "nameValue");
		request.addParameter("class.module.classLoader.defaultAssertionStatus", "true");
		request.addParameter("Class.module.classLoader.defaultAssertionStatus", "true");
		request.addParameter("type.module.classLoader.defaultAssertionStatus", "true");
		request.addParameter("loader.defaultAssertionStatus", "true");
		request.addParameter("domain.codeSource", "");
		request.addParameter("type.name", "java.lang.String");

		ClassHoldingBean target = new ClassHoldingBean();
		ExtendedServletRequestDataBinder binder = new ExtendedServletRequestDataBinder(target, "");
		binder.bind(request);

		assertEquals("nameValue", target.getName());
		assertEquals(0, binder.getBindingResult().getErrorCount());
		PropertyAccessor accessor = ((BeanPropertyBindingResult) binder.getBindingResult()).getPropertyAccessor();
		assertTrue(accessor.isReadableProperty("type.name"));
		assertFalse(accessor.isReadableProperty("type.module"));
		assertFalse(accessor.isReadableProperty("class.module"));
		assertFalse(accessor.isReadableProperty("class.classLoader"));
		assertFalse(accessor.isReadableProperty("loader"));
		assertFalse(accessor.isReadableProperty("domain"));
	}


	public static class ClassHoldingBean {

		private String name;

		private Class<?> type = Object.class;

		public String getName() {
			return this.name;
		}

		public void setName(String name) {
			this.name = name;
		}

		public Class<?> getType() {
			return this.type;
		}

		public ClassLoader getLoader() {
			return getClass().getClassLoader();
		}

		public java.security.ProtectionDomain getDomain() {
			return getClass().getProtectionDomain();
		}
	}

}
