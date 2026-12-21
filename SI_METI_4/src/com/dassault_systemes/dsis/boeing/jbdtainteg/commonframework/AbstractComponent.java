

package com.dassault_systemes.dsis.boeing.jbdtainteg.commonframework;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

import matrix.db.Context;

public abstract class AbstractComponent implements Component, ComponentManagement {
	private Map<Class<?>, Class<?>> SERVICE_REGISTRY = new HashMap<Class<?>, Class<?>>(); 
	private final Map<Class<?>, Service> SERVICE_IMPLEMENTATION_CACHE = new HashMap<Class<?>, Service>(); 
	
	private String name;
	
	public String getName() {
		return this.name;
	}
	
	public void init(Context context, String componentName) throws Exception {
		name = componentName;
		
		updateServiceRegistry(SERVICE_REGISTRY);
		
		for (Class<?> serviceInterface:SERVICE_REGISTRY.keySet()) {
			Class<?> serviceImplClass= SERVICE_REGISTRY.get(serviceInterface);
			try {
				//6592641-deprictaed API
				//Object object = serviceImplClass.newInstance();
				Object object = serviceImplClass.getDeclaredConstructor().newInstance();
				//6592641-deprictaed API
				Service service = (Service)object;
				SERVICE_IMPLEMENTATION_CACHE.put(serviceInterface, service);
			} catch (InstantiationException e) {
				throw new Exception(e);
			} catch (IllegalAccessException e) {
				throw new Exception(e);
			}
		}
	}

	public Set<Class<?>> listServices(Context context) throws Exception {
		return SERVICE_REGISTRY.keySet();
	}

	public Service getService(Class<?> service) throws Exception {
		if (!SERVICE_IMPLEMENTATION_CACHE.containsKey(service)) {
			throw new Exception("Unsupported service '" + service.getName() + "'.");
		}
		return SERVICE_IMPLEMENTATION_CACHE.get(service);
	}

	public boolean providesService(Class<?> serviceInterface) {
		return SERVICE_REGISTRY.containsKey(serviceInterface);
	}
	
	abstract protected void updateServiceRegistry(Map<Class<?>, Class<?>> serviceRegistry);
}
