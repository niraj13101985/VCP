
package com.dassault_systemes.dsis.boeing.jbdtainteg.commonframework;

import matrix.db.Context;

public interface ComponentManagement {
	void init(Context context, String componentName) throws Exception;
}
