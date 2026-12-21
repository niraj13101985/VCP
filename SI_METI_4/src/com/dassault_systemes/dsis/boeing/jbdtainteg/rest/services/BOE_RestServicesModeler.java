package com.dassault_systemes.dsis.boeing.jbdtainteg.rest.services;

//Modified for 24xfd02

//import javax.ws.rs.ApplicationPath;
import jakarta.ws.rs.ApplicationPath;
//Modified for 24xfd02

import com.dassault_systemes.platform.restServices.ModelerBase;
import static com.dassault_systemes.dsis.boeing.jbdtainteg.utilities.BOE_Constants.*;

@ApplicationPath(ModelerBase.REST_BASE_PATH + BOE_JBDTA_SERVICES)
public class BOE_RestServicesModeler extends ModelerBase {

	@Override
	public Class<?>[] getServices() {
		return new Class<?>[] { 
			BOE_DigitalDataPackageExtractorRestService.class
		 };
	}

}
