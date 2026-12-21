
package com.dassault_systemes.dsis.boeing.jbdtainteg.commonframework;

import matrix.db.Context;

public class AbstractService implements Service, ServiceManagement {

	private Component component;
	
	public Component getComponent() {
		return component;
	}

	public void init(Context context, Component component) throws Exception {
		this.component = component;
	}
}
