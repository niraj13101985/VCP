/**
 * BOE_DigitalDataPackageExtractorService
 * 
 * This Program is a Service class for Digital Data Package Extractor Automation Service
 *  
 * 
 */
package com.dassault_systemes.dsis.boeing.jbdtainteg.services;

import java.io.InputStream;
import java.util.Map;

import com.dassault_systemes.dsis.boeing.jbdtainteg.commonframework.Service;
import com.matrixone.apps.domain.DomainObject;
import com.matrixone.apps.domain.util.MapList;

import jakarta.json.JsonObject;
import matrix.db.Context;


public interface BOE_DigitalDataPackageExtractorService extends Service {
	
	/**
	 * 
	 * and invoke dispatch service end point for Call back service
	 * 
	 * 
	 * @param context
	 * @param mpParamMAP
	 * @return
	 * @throws Exception
	 */
	
	public String getConfigurationServerPropertiesValue(Context context) throws Exception;
	public String generatePackageAttrAndManifest(Context context, Map<String, String> mpParamMAP) throws Exception;
	public String postRequestToExtract3DXMLStepXMLManifest(Context context, Map<String, String> mpParamMAP) throws Exception;
	
	public String getExchangedPartsStatusWithIds(Context context,String strId) throws Exception;
	public String getExpandedExchangedPartsStatusWithIds(Context context,String strId) throws Exception;
	public String getObjectdetails(Context context,String strId) throws Exception;
	public String getInstanceRefHasChildPart(Context context,String strId) throws Exception;
	public String validateUploadedPartsZipFile(Context context,Map<String, String> mpParamMAP) throws Exception;
	public void removeIPClassesFrom3DXMLFile(String strFileName, String strFilePath) throws Exception;

	public JsonObject generateModelManifestFileAndCheckinToDerivedOutput(Context context, DomainObject domObj,Map hmMap, MapList mlChildItem, String strFilePath) throws Exception;
	public String createCADModelManifest(DomainObject OOTBDO, Context context, Map<String, String> hmMap, String strFilePath, String strPartName, String packageName) throws Exception;
	public void createTDPArchitecturalModelManifest(DomainObject OOTBDO, Context context, Map<String, String> hmMap, String strFilePath, String strPartName, String packageName) throws Exception;
	public void createTDPRequirementModelManifest(DomainObject OOTBDO, Context context, Map<String, String> hmMap, String strFilePath, String strPartName, String packageName) throws Exception;
	public void createTDPBehavioralManifest (DomainObject OOTBDO, Context context, Map<String, String> hmMap, String strFilePath, String strPartName, String packageName) throws Exception;
}
