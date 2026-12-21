package com.dassault_systemes.dsis.boeing.jbdtainteg.services.impl;

import java.util.Map;

import com.dassault_systemes.dsis.boeing.jbdtainteg.commonframework.AbstractComponent;
import com.dassault_systemes.dsis.boeing.jbdtainteg.services.BOE_DigitalDataPackageExtractorService;

public class BOE_JBDTAComponent extends AbstractComponent {
	@Override
	protected void updateServiceRegistry(Map<Class<?>, Class<?>> serviceRegistry) {		
		serviceRegistry.put(BOE_DigitalDataPackageExtractorService.class, BOE_DigitalDataPackageExtractorServiceImpl.class);
		
	}
}
