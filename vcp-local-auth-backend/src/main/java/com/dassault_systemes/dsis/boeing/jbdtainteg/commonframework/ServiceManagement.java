
package com.dassault_systemes.dsis.boeing.jbdtainteg.commonframework;

import matrix.db.Context;

public interface ServiceManagement {
	void init(Context context, Component component) throws Exception;
}
