
package com.dassault_systemes.dsis.boeing.jbdtainteg.commonframework;

import java.util.Set;

import matrix.db.Context;

public interface Component {
	String getName();
	
	boolean providesService(Class<?> service);
	
	Set<Class<?>> listServices(Context context) throws Exception;
	
	Service getService(Class<?> service) throws Exception;
}
