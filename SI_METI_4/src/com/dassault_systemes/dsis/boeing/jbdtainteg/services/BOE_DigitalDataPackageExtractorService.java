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
	public String getMDzipDocs(Context context) throws Exception;
	public String getSSCRiskDocs(Context context) throws Exception;
	public String getConfigurationServerPropertiesValue(Context context) throws Exception;
	public String checkInFile(Context context, Map<String, String> mpParamMAP) throws Exception;
	public String createDDPImportRequestedData(Context context, Map<String, String> mpParamMAP) throws Exception;
	public String setInterfaceOnPackageOrPublication(Context context, Map<String, String> mpParamMAP) throws Exception;
	public String generatePackageAttrAndManifest(Context context, Map<String, String> mpParamMAP) throws Exception;
	public String postRequestToCreateMDzipDocument(Context context, Map<String, String> mpParamMAP) throws Exception;
	public String postRequestToExtract3DXMLStepXMLManifest(Context context, Map<String, String> mpParamMAP) throws Exception;
	public String getPackagesManifestData(Context context) throws Exception;
	public String getPublicationDataRoutesInfo(Context context) throws Exception;
	public String getDDPExchangedStatus(Context context,String strtimeZonePref) throws Exception;
	public String getImportedDDPStatus(Context context,String strtimeZonePref) throws Exception;
	public String getExchangedPartsStatus(Context context) throws Exception;
	public String getExchangedPartsStatusWithIds(Context context,String strId) throws Exception;
	public String getExpandedExchangedPartsStatusWithIds(Context context,String strId) throws Exception;
	public String getPackageContents(Context context,String strId) throws Exception;
	public String getObjectdetails(Context context,String strId) throws Exception;
	public String getInstanceRefHasChildPart(Context context,String strId) throws Exception;
	public String getPackageAttributes(Context context,String strId) throws Exception;
	public String getPartDerivedOutputFiles(Context context,String strId,String timeZonePref) throws Exception;
	public String getPartsDerivedOutputFiles(Context context,String strId,String strtimeZonePref) throws Exception;
	public String validateUploadedPartsZipFile(Context context,Map<String, String> mpParamMAP) throws Exception;
	public String getPackageId(Context context,String strTitle) throws Exception;
	public String getPackageIdFromName(Context context,String strName) throws Exception;
	public String getPackageAttrAndManifestDerivedOutputId(Context context,String strId) throws Exception;
	public JsonObject generateModelManifestFileAndCheckinToDerivedOutput(Context context, DomainObject domObj,Map hmMap, MapList mlChildItem, String strFilePath) throws Exception;
	public String exportDDPZipFile(Context context,String strId,String strName,String strTimeZonePref) throws Exception;
	public String checkClassesBeforeDeletePackageOrPublications(Context context,String strId,String strState) throws Exception;
	public String updateDDPImportStatus(Context context,String strId,String strStatus) throws Exception;
	public String allowToPublishContent(Context context,String strId) throws Exception;
	public String submitForAutoImport(Context context,String strId,String strTimeZonePref) throws Exception;
	public String rejectDDP(Context context,String strId,String strTimeZonePref) throws Exception;
	public String submitForImport(Context context,String strId,String strTimeZonePref) throws Exception;
	public String dxmlImportedManually(Context context,String strId,String strTimeZonePref) throws Exception;
	public String updateModelManifestWithDataType(Context context,Map<String, String> mpParamMAP) throws Exception;
	public String setPackageOrPublicationORG(Context context,String strId, String strReceivingOrganizationName, String strFilterByParts, String strConsumingApplication) throws Exception;
}
