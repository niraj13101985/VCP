
package com.dassault_systemes.dsis.boeing.jbdtainteg.commonframework;

import java.io.InputStream;
import java.util.Hashtable;
import java.util.Map;
import java.util.Properties;

import matrix.db.Context;

public class ComponentFactory {
	
	private static final Map<String, Component> COMPONENT_CACHE = new Hashtable<String, Component>();
	
	/**
	 * Gets component instance from specified component name. 
	 * 
	 * The component implementation class should be specified in properties file. The convention of the property
	 * key to be mentioned to specify component is mentioned below as information for the componentName parameter.
	 * This component class must have default constructor.
	 * 
	 * The component instances are cached by default. 
	 * 
	 * @param context The eMatrix Context object
	 * @param componentName The component name. 
	 *                      The name cannot have _ character.
	 *                      The component implementation class is found by referring to the property
	 *                      named Framework.Component.<componentName with spaces replaced with _>
	 * @return The Component interface implementation reference
	 * @throws Exception if operation fails 
	 */
	public static Component getInstance(Context context, String componentName) throws Exception {
		return getInstance(context, componentName, true);
	}
	
	/**
	 * Gets component instance from specified component name. 
	 * 
	 * The component implementation class should be specified in properties file. The convention of the property
	 * key to be mentioned to specify component is mentioned below as information for the componentName parameter.
	 * This component class must have default constructor.
	 * 
	 * The component instances are cached by default. Next time call to this method will get the component reference
	 * from internal cache. Due to this behavior the 'init' method on component will be invoked for the first time.
	 * 
	 * @param context The eMatrix Context object
	 * @param componentName The component name. 
	 *                      The component implementation class is found by referring to the property
	 * @param useCache if true then internal component cache will be used to store the component reference for future use.
	 *                 The cached components will be initialized only once in the lifetime of the component reference.
	 * @return The Component interface implementation reference
	 * @throws Exception if operation fails 
	 */
	private static Component getInstance(Context context, final String componentName, boolean useCache) throws Exception {
	
		String newComponentName = componentName.replaceAll(" ", "_");
	
		if (useCache) {
			if (COMPONENT_CACHE.containsKey(newComponentName)) {
				return COMPONENT_CACHE.get(newComponentName);
			}
		}
		
		try {
		
			InputStream inputStream = ComponentFactory.class.getClassLoader().getResourceAsStream("DSISBoeing.properties");
			Properties prop = new Properties();
			prop.load(inputStream);
			String componentClass = prop.getProperty("Framework.Component." + componentName);
			
			Class<?> classObj = Class.forName(componentClass);
			
			Object object;
			try {
				//6592641-deprictaed API
				//object = classObj.newInstance();
				object = classObj.getDeclaredConstructor().newInstance();
				//6592641-deprictaed API
			} catch (InstantiationException e) {
				throw new Exception(e);
			} catch (IllegalAccessException e) {
				throw new Exception(e);
			}
			
			if (object instanceof ComponentManagement) {
				ComponentManagement componentManagement = (ComponentManagement) object;
				componentManagement.init(context, newComponentName);
			}
			
			Component component = (Component)object;
			if (useCache && !COMPONENT_CACHE.containsKey(newComponentName)) {
				COMPONENT_CACHE.put(newComponentName, component);
			}
			
			return component;
		} catch (ClassNotFoundException exception) {
			exception.printStackTrace();
			throw new Exception(exception);
		} catch (Exception exception) {
			exception.printStackTrace();
			throw new Exception(exception);
		}
	}
}
