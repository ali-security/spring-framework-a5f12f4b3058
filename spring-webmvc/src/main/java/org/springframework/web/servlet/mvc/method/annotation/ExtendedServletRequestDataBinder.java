/*
 * Copyright 2002-2017 the original author or authors.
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

import java.beans.PropertyDescriptor;
import java.security.ProtectionDomain;
import java.util.Map;
import javax.servlet.ServletRequest;

import org.springframework.beans.BeanUtils;
import org.springframework.beans.BeanWrapper;
import org.springframework.beans.BeanWrapperImpl;
import org.springframework.beans.MutablePropertyValues;
import org.springframework.beans.NotWritablePropertyException;
import org.springframework.beans.PropertyAccessorUtils;
import org.springframework.lang.Nullable;
import org.springframework.validation.AbstractPropertyBindingResult;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.web.bind.ServletRequestDataBinder;
import org.springframework.web.servlet.HandlerMapping;

/**
 * Subclass of {@link ServletRequestDataBinder} that adds URI template variables
 * to the values used for data binding.
 *
 * @author Rossen Stoyanchev
 * @since 3.1
 */
public class ExtendedServletRequestDataBinder extends ServletRequestDataBinder {

	/**
	 * Create a new instance, with default object name.
	 * @param target the target object to bind onto (or {@code null}
	 * if the binder is just used to convert a plain parameter value)
	 * @see #DEFAULT_OBJECT_NAME
	 */
	public ExtendedServletRequestDataBinder(@Nullable Object target) {
		super(target);
	}

	/**
	 * Create a new instance.
	 * @param target the target object to bind onto (or {@code null}
	 * if the binder is just used to convert a plain parameter value)
	 * @param objectName the name of the target object
	 * @see #DEFAULT_OBJECT_NAME
	 */
	public ExtendedServletRequestDataBinder(@Nullable Object target, String objectName) {
		super(target, objectName);
	}


	/**
	 * Bind through a {@link BeanWrapper} that hides the same properties as the
	 * spring-beans {@code CachedIntrospectionResults} fix for CVE-2022-22965:
	 * only name variants on {@link Class}, and no {@code ClassLoader} or
	 * {@code ProtectionDomain} typed properties on any bean.
	 */
	@Override
	protected AbstractPropertyBindingResult createBeanPropertyBindingResult() {
		AbstractPropertyBindingResult defaults = super.createBeanPropertyBindingResult();
		BeanPropertyBindingResult result = new RestrictedBeanPropertyBindingResult(getTarget(),
				getObjectName(), isAutoGrowNestedPaths(), getAutoGrowCollectionLimit());
		if (getConversionService() != null) {
			result.initConversion(getConversionService());
		}
		result.setMessageCodesResolver(defaults.getMessageCodesResolver());
		return result;
	}

	/**
	 * Merge URI variables into the property values to use for data binding.
	 */
	@Override
	@SuppressWarnings("unchecked")
	protected void addBindValues(MutablePropertyValues mpvs, ServletRequest request) {
		String attr = HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE;
		Map<String, String> uriVars = (Map<String, String>) request.getAttribute(attr);
		if (uriVars != null) {
			uriVars.forEach((name, value) -> {
				if (mpvs.contains(name)) {
					if (logger.isWarnEnabled()) {
						logger.warn("Skipping URI variable '" + name +
								"' because request contains bind value with same name.");
					}
				}
				else {
					mpvs.addPropertyValue(name, value);
				}
			});
		}
	}



	@SuppressWarnings("serial")
	private static class RestrictedBeanPropertyBindingResult extends BeanPropertyBindingResult {

		RestrictedBeanPropertyBindingResult(@Nullable Object target, String objectName,
				boolean autoGrowNestedPaths, int autoGrowCollectionLimit) {

			super(target, objectName, autoGrowNestedPaths, autoGrowCollectionLimit);
		}

		@Override
		protected BeanWrapper createBeanWrapper() {
			if (getTarget() == null) {
				throw new IllegalStateException("Cannot access properties on null bean instance '" + getObjectName() + "'");
			}
			return new RestrictedBeanWrapper(getTarget());
		}
	}


	private static class RestrictedBeanWrapper extends BeanWrapperImpl {

		RestrictedBeanWrapper(Object object) {
			super(object);
		}

		RestrictedBeanWrapper(Object object, String nestedPath, RestrictedBeanWrapper parent) {
			super(object, nestedPath, parent.getWrappedInstance());
			setExtractOldValueForEditor(parent.isExtractOldValueForEditor());
			setAutoGrowNestedPaths(parent.isAutoGrowNestedPaths());
			setAutoGrowCollectionLimit(parent.getAutoGrowCollectionLimit());
			setConversionService(parent.getConversionService());
		}

		@Override
		protected BeanWrapperImpl newNestedPropertyAccessor(Object object, String nestedPath) {
			return new RestrictedBeanWrapper(object, nestedPath, this);
		}

		@Override
		protected BeanWrapperImpl getPropertyAccessorForPropertyPath(String propertyPath) {
			int pos = PropertyAccessorUtils.getFirstNestedPropertySeparatorIndex(propertyPath);
			String property = PropertyAccessorUtils.getPropertyName(pos > -1 ? propertyPath.substring(0, pos) : propertyPath);
			PropertyDescriptor pd = BeanUtils.getPropertyDescriptor(getWrappedClass(), property);
			if (pd != null && isHidden(pd)) {
				throw new NotWritablePropertyException(getRootClass(), getNestedPath() + property,
						"Bean property '" + property + "' is not exposed for data binding");
			}
			return (BeanWrapperImpl) super.getPropertyAccessorForPropertyPath(propertyPath);
		}

		private boolean isHidden(PropertyDescriptor pd) {
			if (Class.class == getWrappedClass() && !"name".equals(pd.getName()) && !pd.getName().endsWith("Name")) {
				return true;
			}
			Class<?> type = pd.getPropertyType();
			return (type != null && (ClassLoader.class.isAssignableFrom(type) || ProtectionDomain.class.isAssignableFrom(type)));
		}
	}

}
