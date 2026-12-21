/**
 * BOE_DigitalDataPackageExtractorServiceImpl
 * 
 * This Program is Implentation class for Digital Data Package Extractor Service
 *  
 * Copyright (c) Boeing 
 * 
 * All Rights Reserved.
 * This program contains proprietary and trade secret information of
 * Boeing. Copyright notice is precautionary only and does not
 * evidence any actual or intended publication of such program.
 * 
 */

package com.dassault_systemes.dsis.boeing.jbdtainteg.services.impl;

import static com.dassault_systemes.dsis.boeing.jbdtainteg.utilities.BOE_Constants.*;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Date;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.Scanner;
import java.util.TimeZone;
import java.util.UUID;
import java.util.stream.Stream;
import java.text.SimpleDateFormat;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

import com.matrixone.apps.domain.util.eMatrixDateFormat;

import java.io.*;
import java.net.URL;
import java.net.URLConnection;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.nio.channels.FileChannel;
import java.sql.Timestamp;
import java.util.zip.*;

import matrix.db.BusinessInterface;
import matrix.db.BusinessInterfaceList;
import jakarta.activation.DataHandler;
import jakarta.activation.FileDataSource;
import jakarta.json.Json;
import jakarta.json.JsonObjectBuilder;
import jakarta.json.JsonReader;
import jakarta.mail.Message;
import jakarta.mail.Session;
import jakarta.mail.Transport;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeBodyPart;
import jakarta.mail.internet.MimeMessage;
import jakarta.mail.internet.MimeMultipart;
import jakarta.ws.rs.core.MediaType;

import javax.net.ssl.HttpsURLConnection;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.transform.OutputKeys;
import javax.xml.transform.Transformer;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;
import javax.xml.xpath.XPath;
import javax.xml.xpath.XPathConstants;
import javax.xml.xpath.XPathFactory;
import javax.xml.transform.TransformerException;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.xml.sax.InputSource;

import com.dassault_systemes.dsis.boeing.jbdtainteg.commonframework.AbstractService;
import com.dassault_systemes.dsis.boeing.jbdtainteg.services.BOE_DigitalDataPackageExtractorService;
import com.matrixone.apps.domain.DomainConstants;
import com.matrixone.apps.domain.util.StringUtil;
import com.matrixone.apps.framework.ui.UIUtil;

import matrix.db.BusinessObject;
import matrix.db.Context;
import matrix.db.Page;
import matrix.util.StringList;
import jakarta.json.JsonArrayBuilder;
import jakarta.json.JsonObject;

import com.matrixone.apps.domain.DomainObject;
import com.matrixone.apps.domain.DomainRelationship;
import com.matrixone.apps.domain.util.MapList;
import com.matrixone.apps.domain.util.MqlUtil;
import matrix.db.MQLCommand;
import com.matrixone.apps.domain.util.PersonUtil;
import com.matrixone.apps.domain.util.PropertyUtil;
import com.matrixone.apps.domain.util.ContextUtil;
import com.matrixone.apps.domain.util.EnoviaResourceBundle;
import com.matrixone.apps.domain.util.FrameworkUtil;

import org.apache.commons.io.FileUtils;
import org.apache.commons.io.IOUtils;
import org.json.JSONObject;
import org.json.JSONTokener;


public class BOE_DigitalDataPackageExtractorServiceImpl extends AbstractService implements BOE_DigitalDataPackageExtractorService {	
	
public final Logger LOGGER = LoggerFactory.getLogger(BOE_DigitalDataPackageExtractorServiceImpl.class);
public String strPartInfoFile = null;
public String strConsumingApp = null;
public String strPartReportContents = null;
public StringList slDocFiles = null;
public int BUFFER_SIZE = 256 * 1024; // 256 KB — better for large files (was 64 KB)
public boolean isXMLValidated = false;
public String xsdValidationReport = "";

enum ModelType { ARCHITECTURE, REQUIREMENT }

public int counter = 0;

// ========================================================================
// Data holders
// ========================================================================

/** A UML element extracted from the model XML. */
public class UmlElement {
    String xmiId;
    String name;
    String xmiType;   // e.g. uml:Model, uml:Package, uml:Class
    String parentId;  // xmi:id of the parent element (null for root)
}

/**
 * @param context	logged in user's context 
 * @param paramMap holds the value passed from service for required data filtering 
 * @return	String in JSON format, containing data extracted from enovia .
 * @throws Exception when operation fails
 */
@SuppressWarnings({ RAW_TYPES, DEPRECATION })
public String postRequestToExtract3DXMLStepXMLManifest(Context context , Map<String, String> paramMap)  throws Exception {
	
	String sReturn = EMPTY;
	String strURL = EnoviaResourceBundle.getProperty(context, BOE_AUTO_FRAME_DISPATCH_PUBLISH_KAFKA_URL);
	String strFilePath = (String)paramMap.get(FILE_PATH);
	if(paramMap!=null && !paramMap.isEmpty()) {
		String strType = (String)paramMap.get(TYPE);
		String strData = (String)paramMap.get(DATA);
		
		if(UIUtil.isNotNullAndNotEmpty(strType) && (strType.contains(XML) || strType.contains(STEP)) && strType.contains(ATTR) && UIUtil.isNotNullAndNotEmpty(strData)) {
			sReturn = prepareXMLAttributeFiles(context,strType,strData,strFilePath,ATTR);
			System.out.println("sReturn::::::::postRequestToExtract3DXMLStepXMLManifest::::::::::::::::::::"+sReturn);
			if(UIUtil.isNotNullAndNotEmpty(sReturn)) {
				paramMap.put(DATA,strPartInfoFile);
				paramMap.put(TYPE,JBDTA_EXPORT);
				sReturn = invokeRestFileService(strURL, paramMap);
			}
		} else if(UIUtil.isNotNullAndNotEmpty(strType) && strType.contains(JBDTA_IMPORT)){
			sReturn = invokeRestFileService(strURL, paramMap);
		}
	}
	
	return sReturn;
	
}

@SuppressWarnings({ RAW_TYPES, DEPRECATION })
public String postRequestToCreateMDzipDocument(Context context , Map<String, String> paramMap)  throws Exception {
	JsonObjectBuilder output = Json.createObjectBuilder();
	String strType = (String)paramMap.get(TYPE);
	String strFilePath = (String)paramMap.get(FILE_PATH);
	String strFileName = (String)paramMap.get(FILE_NAME);
	String strTitle = (String)paramMap.get(TITLE);
	String strTypeContains = (String)paramMap.get(TYPE_CONTAINS);
	String strMDZipDocName = null;
	
	if (paramMap.containsKey(BOE_MDZIP_DOC_NAME)) {
		strMDZipDocName = (String)paramMap.get(BOE_MDZIP_DOC_NAME);
    } else {
    	strMDZipDocName = EMPTY;
    }
	
	try {
	ContextUtil.startTransaction(context, true);
	String DocumentPolicyAdminAlias = FrameworkUtil.getAliasForAdmin(context,POLICY, TYPE_DOCUMENT_POLICY, true);
	String TYPE_NAME_GENERATOR_DOCUMENT = FrameworkUtil.getAliasForAdmin(context,TYPE, TYPE_DOCUMENT,true);
	String strDocObjectId = FrameworkUtil.autoName(context,TYPE_NAME_GENERATOR_DOCUMENT,DocumentPolicyAdminAlias);
	DomainObject OOTBDO = DomainObject.newInstance(context, strDocObjectId);
	Map attrMapForOOTB = new HashMap();
	attrMapForOOTB.put(KEY_TITLE,strTitle);
	
	OOTBDO.setAttributeValues(context,attrMapForOOTB);
	if(UIUtil.isNotNullAndNotEmpty(strType) && strType.contains(JBDTA_EXPORT_SSC_RISK_DATA)) {
		
		OOTBDO.setDescription(context, MODEL_DATA_FILE_NAME+strFileName+PIPE_REQUESTING_USER+(String)paramMap.get(KEY_REQUESTING_USER)+PIPE_MODEL_DATA_TYPE+(String)paramMap.get(KEY_MODEL_DATA_TYPE)+PIPE_CONSUMING_APP+(String)paramMap.get(KEY_CONSUMING_APP));
	}
	else if(UIUtil.isNotNullAndNotEmpty(strType) && strType.contains(TYPE_DDP_IMPORT_REQUEST)) {
		
		if(strTypeContains!=null && strTypeContains.contains(TYPE_MDZIP))
			OOTBDO.setDescription(context, DESC_SUPPLIER_CAMEO_MDZIP_FILE_NAME+strFileName+PIPE_REQUESTING_USER+(String)paramMap.get(KEY_REQUESTING_USER)+DESC_PIPE_MSOSA_MODEL_TYPE_SUPPLIER_DDP_IMPORT_REQUEST);
		else
			OOTBDO.setDescription(context, DESC_SUPPLIER_MODEL_DATA_FILE_NAME+strFileName+PIPE_REQUESTING_USER+(String)paramMap.get(KEY_REQUESTING_USER)+DESC_PIPE_MSOSA_MODEL_TYPE_SUPPLIER_DDP_IMPORT_REQUEST);
		
		strMDZipDocName = checkMDZipDocName(strMDZipDocName,(String)OOTBDO.getName(context));
		paramMap.put(BOE_MDZIP_DOC_NAME,strMDZipDocName);
	}
	else {
		
		OOTBDO.setDescription(context, DESC_CAMEO_MDZIP_FILE_NAME+strFileName+PIPE_REQUESTING_USER+(String)paramMap.get(KEY_REQUESTING_USER)+PIPE_MSOSA_MODEL_TYPE+(String)paramMap.get(KEY_MSOSA_MODEL_TYPE)+PIPE_CONSUMING_APP+(String)paramMap.get(KEY_CONSUMING_APP));
	}
	OOTBDO.checkinFile(context, true, false, EMPTY, FORMAT_GENERIC, strFileName, strFilePath);
	
	DomainObject ActiveDocDOM = DomainObject.newInstance(context);
	String strActiveDocName= UUID.randomUUID().toString();
	attrMapForOOTB.put(KEY_TITLE,strFileName);
	ActiveDocDOM.createObject(context, TYPE_DOCUMENT, strActiveDocName, DomainConstants.EMPTY_STRING, TYPE_DOCUMENT_VERSION_POLICY, VAULT_ESERVICE_PRODUCTION);
	ActiveDocDOM.setAttributeValues(context, attrMapForOOTB);
	
	if(UIUtil.isNotNullAndNotEmpty(strType) && strType.contains(JBDTA_EXPORT_SSC_RISK_DATA))
		ActiveDocDOM.setDescription(context, MODEL_DATA_FILE_NAME+strFileName+PIPE_REQUESTING_USER+(String)paramMap.get(KEY_REQUESTING_USER)+PIPE_SSC_RISK_DATA_TYPE+(String)paramMap.get(KEY_SSC_RISK_DATA_TYPE));
	else
		ActiveDocDOM.setDescription(context, DESC_CAMEO_MDZIP_FILE_NAME+strFileName+PIPE_REQUESTING_USER+(String)paramMap.get(KEY_REQUESTING_USER)+PIPE_MSOSA_MODEL_TYPE+(String)paramMap.get(KEY_MSOSA_MODEL_TYPE));
	
	
	DomainRelationship.connect(context, OOTBDO, REL_ACTIVE_VERSION, ActiveDocDOM);
	DomainRelationship.connect(context, OOTBDO, REL_LATEST_VERSION, ActiveDocDOM);
	
	ContextUtil.pushContext(context);
	MqlUtil.mqlCommand(context, TRIGGER_DOLLER_ONE, OFF);
	OOTBDO.promote(context);
	ContextUtil.commitTransaction(context);
	MqlUtil.mqlCommand(context, TRIGGER_DOLLER_ONE, ON);
	ContextUtil.popContext(context);
	
	if(UIUtil.isNotNullAndNotEmpty(strType) && strType.contains(JBDTA_EXPORT_MDZIP))
		output.add(KEY_SUCCESS, SUCCESSFULLY_UPLOADED_MDZIP + FILE_ON_DOCUMENT+OOTBDO.getName()+FOR_PROCESS_IN_VCP); 
	else
		output.add(KEY_SUCCESS, SUCCESSFULLY_UPLOADED_MODEL_DATA + FILE_ON_DOCUMENT+OOTBDO.getName()+FOR_PROCESS_IN_VCP);
	
	}catch (Exception e) {
		ContextUtil.abortTransaction(context);
		output.add(KEY_ERROR, e.getMessage()); 
		e.printStackTrace();
	}
	
	if(UIUtil.isNotNullAndNotEmpty(strType) && !strType.contains(TYPE_DDP_IMPORT_REQUEST))
		deleteFileAndFolder(strFilePath);
		
	return output.build().toString();
}


private String checkMDZipDocName(String strMDZipDocName, String name) throws Exception {
	String strDocNames = null;
	
	if(UIUtil.isNotNullAndNotEmpty(strMDZipDocName)) {
		strDocNames = strMDZipDocName + COMMA + name;
	} else {
		strDocNames = name;
	}
	
	return strDocNames;
}

public String setInterfaceOnPackageOrPublication(Context context , Map<String, String> paramMap)  throws Exception {
	
	JsonObjectBuilder output = Json.createObjectBuilder();
	
	String strId = (String)paramMap.get(ID);
	String strName = (String)paramMap.get(NAME);
	String strProject = (String)paramMap.get(PROJECT);
	
	ContextUtil.pushContext(context, USER_AGENT,DomainConstants.EMPTY_STRING, DomainConstants.EMPTY_STRING);
	if(UIUtil.isNotNullAndNotEmpty(strId) && UIUtil.isNotNullAndNotEmpty(strName) && strName.contains(CONSTANT_PUB)) {
		try{	
			
			StringList objectSelects = new StringList();
			objectSelects.add(SELECT_ATTRIBUTE_TITLE);
		    objectSelects.add(OWNER);
		    objectSelects.add(ORIGINATED);
		    objectSelects.add(ORGANIZATION);
		    objectSelects.add(PROJECT);
		    objectSelects.add(CURRENT);
		    objectSelects.add(CURRENT_DOT_ACTUAL);
		    objectSelects.add(STATE_FROZEN_ACTUAL_STR);
		    objectSelects.add(STATE_RELEASED_ACTUAL_STR);
		    
			addInterface(context, strId, ITF_BOE_TDP_PUBLICATION_EXT);
			output.add(KEY_SUCCESS, SUCCESSFULLY_MODIFIED); 
			
			DomainObject domObj = DomainObject.newInstance(context, strId);
			StringList slFormats = domObj.getInfoList(context, TO_TDP_PACKAGE_PUBLICATION_FROM_ATTRIBUTE_TDP_EXPORT_FORMATS);
			String strPUBFormat = EMPTY;
			int slFormatsSize = slFormats.size();
			domObj.setAttributeValue(context, ATTR_TDP_EXPORT_FORMATS, strPUBFormat);
			if(slFormatsSize>0) {
				for(int i=0;i<slFormatsSize;i++) {
					strPUBFormat += (String)slFormats.get(i);
					
					if(i<slFormatsSize-1)
						strPUBFormat += COMMA;
				}
			}
			
			
		    Map hmMap = domObj.getInfo(context, objectSelects);
		    Map hmFinalMap = new HashMap();
		    if(hmMap!=null && !hmMap.isEmpty()) {
		    	hmFinalMap.put(ATTR_BOE_TDP_PACKAGE_MANIFEST_FILE_NAME,(String)hmMap.get(SELECT_ATTRIBUTE_TITLE));
		    	hmFinalMap.put(ATTR_BOE_TDP_PROJECT_NAME,(String)hmMap.get(PROJECT));
		    	hmFinalMap.put(ATTR_BOE_TDP_ACKNOWLEDGE,EMPTY);
		    	hmFinalMap.put(ATTR_BOE_TDP_CREATION_DATE,(String)hmMap.get(ORIGINATED));
		    	
		    	hmFinalMap.put(ATTR_BOE_TDP_AUTHERS_FULL_NAME,(String)PersonUtil.getFullName(context, (String)hmMap.get(OWNER)));
		    	hmFinalMap.put(ATTR_BOE_TDP_AUTHERS_ORGANAZATION_NAME,(String)hmMap.get(ORGANIZATION));
		    	hmFinalMap.put(ATTR_BOE_TDP_AUTHERS_ROLE,(String)PersonUtil.getActiveSecurityContext(context));
		    	hmFinalMap.put(ATTR_BOE_TDP_AUTHERS_EMAIL_ADDRESS,(String)PersonUtil.getEmail(context,(String)hmMap.get(OWNER)));
		    	hmFinalMap.put(ATTR_BOE_TDP_AUTHERS_PHONE_NUMBER,EMPTY);
		    	hmFinalMap.put(ATTR_BOE_TDP_PACKAGE_NAME,strProject);
		    	hmFinalMap.put(ATTR_TDP_EXPORT_FORMATS,strPUBFormat);
		    	domObj.setAttributeValues(context, hmFinalMap);
		    	ContextUtil.popContext(context);
		    }
		}
		catch(Exception e){

			e.printStackTrace();

		}
	}
	
	return output.build().toString();
	
}


public String checkInFile(Context context , Map<String, String> paramMap)  throws Exception {
	
	JsonObjectBuilder output = Json.createObjectBuilder();
	if(paramMap!=null && !paramMap.isEmpty()) {
		String strId = (String)paramMap.get(ID);
		String strIsDerivedOutExists = (String)paramMap.get(IS_DERIVED_OUTPUT_EXISTS);
		
		String strFormat = (String)paramMap.get(KEY_FORMAT);
		String strFilePath = (String)paramMap.get(FILE_PATH);
		String strFileName = (String)paramMap.get(FILE_NAME);
		String strUploadOptions = null;
		
		if(paramMap.containsKey(KEY_UPLOAD_OPTION))
			strUploadOptions = (String)paramMap.get(KEY_UPLOAD_OPTION);
		else
			strUploadOptions = EMPTY;
		
		
		String strUserName = context.getUser();
		DomainObject domDerivedObj = null;
		StringList objectSelects = new StringList();
	    objectSelects.add(KEY_PHYSICALID);
	    String strUser = context.getUser();
	    StringList relSelects = new StringList();
	    relSelects.add(DomainConstants.SELECT_RELATIONSHIP_ID);
	    String strTempFileInfo = null;
	    String zipOutPUT = null;
	    
	    if(UIUtil.isNotNullAndNotEmpty(strFormat) && strFormat.equals(CONSTANT_3DXML) && (strFileName.contains(EXT_SMALL_3DXML) || strFileName.contains(EXT_CAPITAL_3DXML))) {
			
	    	removeIPClassesFrom3DXMLFile(strFileName,strFilePath);
	    	
		} else if(UIUtil.isNotNullAndNotEmpty(strFormat) && strFormat.equals(CONSTANT_ZIP) && (strFileName.contains(EXT_SMALL_ZIP) || strFileName.contains(EXT_CAPITAL_ZIP))){
			zipOutPUT = validateUploadedPartsZipFile(context,paramMap);
			
			if(UIUtil.isNotNullAndNotEmpty(strPartReportContents) && strPartReportContents.contains(KEY_ERROR))
				return zipOutPUT;
			
		}
	    
		domDerivedObj = DomainObject.newInstance(context, strId);
		if(UIUtil.isNotNullAndNotEmpty(strIsDerivedOutExists) && strIsDerivedOutExists.equals(CONSTANT_NO)) {
			checkinFileOnUploadWithoutDerivedOut(context, domDerivedObj,  objectSelects,  relSelects, strUserName, strUploadOptions, strTempFileInfo, strFileName, strFormat, strFilePath, output);
		}
		
		
		Map hmMap = new HashMap();
		ContextUtil.pushContext(context, USER_AGENT,DomainConstants.EMPTY_STRING, DomainConstants.EMPTY_STRING);
		if(UIUtil.isNotNullAndNotEmpty(strId) && UIUtil.isNotNullAndNotEmpty(strIsDerivedOutExists) && strIsDerivedOutExists.equals(CONSTANT_YES)) {
			
			checkinFileOnUploadWithDerivedOut(context, strId,domDerivedObj,strUserName,strTempFileInfo,hmMap,strUploadOptions,strFileName,strFormat,strFilePath,output);
			
		}
		
		deleteFileAndFolder(strFilePath);
		String sContextUser = context.getUser();
		if(UIUtil.isNotNullAndNotEmpty(sContextUser) && sContextUser.equals(USER_AGENT))
			ContextUtil.popContext(context);
	}
	return output.build().toString();
}

public void checkinFileOnUploadWithDerivedOut(Context context, String strId,DomainObject domDerivedObj,String strUserName, String strTempFileInfo,Map hmMap,String strUploadOptions,String strFileName, String strFormat,String strFilePath,JsonObjectBuilder output) throws Exception {
	try{	
		
		domDerivedObj = DomainObject.newInstance(context, strId);
		domDerivedObj.setOwner(context, strUserName);
		if(UIUtil.isNotNullAndNotEmpty(strUploadOptions) && strUploadOptions.contains(UPLOAD_ELYSIUM_STEP)) {
			strTempFileInfo = domDerivedObj.getInfo(context, SELECT_DERIVEDOUTPUT_ENTITY_DERIVEDOUTPUT_STREAM_MANIFEST);
			if(UIUtil.isNotNullAndNotEmpty(strTempFileInfo) && !strTempFileInfo.contains(ELYSIUM_FILE+strFileName)) {
				strTempFileInfo += PIPE + ELYSIUM_FILE+strFileName;
				domDerivedObj.setAttributeValue(context, ATTR_DERIVEDOUTPUT_ENTITY_DERIVEDOUTPUT_STREAM_MANIFEST, strTempFileInfo);
			}
			else if (UIUtil.isNullOrEmpty(strTempFileInfo)) {
				strTempFileInfo = ELYSIUM_FILE+strFileName;
				domDerivedObj.setAttributeValue(context, ATTR_DERIVEDOUTPUT_ENTITY_DERIVEDOUTPUT_STREAM_MANIFEST, strTempFileInfo);
			}
				
		}
		
		hmMap.put(NAME, domDerivedObj.getInfo(context, NAME));
		if(UIUtil.isNotNullAndNotEmpty(strFormat) && strFormat.equals(CONSTANT_3DXML) && (strFileName.contains(EXT_SMALL_3DXML) || strFileName.contains(EXT_CAPITAL_3DXML))) {
			domDerivedObj.checkinFile(context, true, false, EMPTY, strFormat, strFileName, strFilePath);
			output.add(KEY_SUCCESS, FILE_SPACE+ strFileName +CHECKEDIN_SUCCESSFULLY);
		}
		else if(UIUtil.isNotNullAndNotEmpty(strFormat) && strFormat.equals(STEP) && (strFileName.contains(EXT_STEP)  || strFileName.contains(EXT_STP))) {
			domDerivedObj.checkinFile(context, true, false, EMPTY, strFormat, strFileName, strFilePath);
			output.add(KEY_SUCCESS, FILE_SPACE+ strFileName +CHECKEDIN_SUCCESSFULLY);
		} else if(UIUtil.isNotNullAndNotEmpty(strFormat) && strFormat.equals(CONSTANT_STEP_XML) && (strFileName.contains(EXT_STEPX) || strFileName.contains(EXT_STPX))) {
			domDerivedObj.checkinFile(context, true, false, EMPTY, strFormat, strFileName, strFilePath);
			output.add(KEY_SUCCESS, FILE_SPACE+ strFileName +CHECKEDIN_SUCCESSFULLY);
		} else if(UIUtil.isNotNullAndNotEmpty(strFormat) && (strFormat.equals(FORMAT_GENERIC) || strFormat.equals(CONSTANT_TXT)) && (strFileName.contains(EXT_SMALL_TXT) || strFileName.contains(EXT_CAPITAL_TXT))) {
			domDerivedObj.checkinFile(context, true, false, EMPTY, strFormat, strFileName, strFilePath);
			output.add(KEY_SUCCESS, FILE_SPACE+ strFileName +CHECKEDIN_SUCCESSFULLY);
		} else if(UIUtil.isNotNullAndNotEmpty(strFormat) && strFormat.equals(CONSTANT_ZIP) && (strFileName.contains(EXT_SMALL_ZIP) || strFileName.contains(EXT_CAPITAL_ZIP))) {
			domDerivedObj.checkinFile(context, true, false, EMPTY, strFormat, strFileName, strFilePath);
			output.add(KEY_SUCCESS, FILE_SPACE+ strFileName +CHECKEDIN_SUCCESSFULLY);
		}
		else
			output.add(KEY_ERROR, FILE_FORMAT+strFormat+OR_FILE+strFileName+IS_NOT_SUPPORTED_FOR_CHECKIN_AT_DERIVED_OUTPUT + domDerivedObj.getName());
		
	}
	catch(Exception e){

		e.printStackTrace();
		output.add(KEY_ERROR, e.getMessage());

	}
}

public void checkinFileOnUploadWithoutDerivedOut(Context context,DomainObject domDerivedObj, StringList objectSelects, StringList relSelects,String strUserName,String strUploadOptions,String strTempFileInfo,String strFileName,String strFormat,String strFilePath,JsonObjectBuilder output) throws Exception {
	
    ContextUtil.pushContext(context, USER_AGENT,DomainConstants.EMPTY_STRING, DomainConstants.EMPTY_STRING);
    MapList mlDocItem = domDerivedObj.getRelatedObjects(context, // context
				REL_BOE_DERIVEDOUTPUT_RELATIONSHIP, // relPatern
				TYPE_DERIVEDOUTPUT_ENTITY, // typePattern
				objectSelects, // busSelects
				relSelects, // relSelects
				false, //
				true, //
				(short) 1, //
				EMPTY,
				EMPTY, 
				0);
    
    String sId = null;
    Map hmMap = new HashMap();
    if(mlDocItem!=null && !mlDocItem.isEmpty()) {
   	 Map hmDoc = (Map)mlDocItem.get(0);
   	 sId = (String)hmDoc.get(KEY_PHYSICALID);
   	 
   	 if(UIUtil.isNotNullAndNotEmpty(sId)) {
        	 
   		try{	
			
			domDerivedObj = DomainObject.newInstance(context, sId);
			domDerivedObj.setOwner(context, strUserName);
			if(UIUtil.isNotNullAndNotEmpty(strUploadOptions) && strUploadOptions.contains(UPLOAD_ELYSIUM_STEP)) {
				strTempFileInfo = domDerivedObj.getInfo(context, SELECT_DERIVEDOUTPUT_ENTITY_DERIVEDOUTPUT_STREAM_MANIFEST);
				if(UIUtil.isNotNullAndNotEmpty(strTempFileInfo) && !strTempFileInfo.contains(ELYSIUM_FILE+strFileName)) {
					strTempFileInfo += PIPE + ELYSIUM_FILE+strFileName;
					domDerivedObj.setAttributeValue(context, ATTR_DERIVEDOUTPUT_ENTITY_DERIVEDOUTPUT_STREAM_MANIFEST, strTempFileInfo);
				}
				else if (UIUtil.isNullOrEmpty(strTempFileInfo)) {
					strTempFileInfo = ELYSIUM_FILE+strFileName;
					domDerivedObj.setAttributeValue(context, ATTR_DERIVEDOUTPUT_ENTITY_DERIVEDOUTPUT_STREAM_MANIFEST, strTempFileInfo);
				}
					
			}
			
			
			hmMap.put(NAME, domDerivedObj.getInfo(context, NAME));
			
			if(UIUtil.isNotNullAndNotEmpty(strFormat) && strFormat.equals(CONSTANT_3DXML) && (strFileName.contains(EXT_SMALL_3DXML) || strFileName.contains(EXT_CAPITAL_3DXML))) {
				domDerivedObj.checkinFile(context, true, false, EMPTY, strFormat, strFileName, strFilePath);
				output.add(KEY_SUCCESS, FILE_SPACE+ strFileName +CHECKEDIN_SUCCESSFULLY);
			}
			else if(UIUtil.isNotNullAndNotEmpty(strFormat) && strFormat.equals(STEP) && (strFileName.contains(EXT_STEP)  || strFileName.contains(EXT_STP))) {
				domDerivedObj.checkinFile(context, true, false, EMPTY, strFormat, strFileName, strFilePath);
				output.add(KEY_SUCCESS, FILE_SPACE+ strFileName +CHECKEDIN_SUCCESSFULLY);
			} else if(UIUtil.isNotNullAndNotEmpty(strFormat) && strFormat.equals(CONSTANT_STEP_XML) && (strFileName.contains(EXT_STEPX) || strFileName.contains(EXT_STPX))) {
				domDerivedObj.checkinFile(context, true, false, EMPTY, strFormat, strFileName, strFilePath);
				output.add(KEY_SUCCESS, FILE_SPACE+ strFileName +CHECKEDIN_SUCCESSFULLY);
       		} else if(UIUtil.isNotNullAndNotEmpty(strFormat) && (strFormat.equals(FORMAT_GENERIC) || strFormat.equals(CONSTANT_TXT)) && (strFileName.contains(EXT_SMALL_TXT) || strFileName.contains(EXT_CAPITAL_TXT))) {
				domDerivedObj.checkinFile(context, true, false, EMPTY, strFormat, strFileName, strFilePath);
				output.add(KEY_SUCCESS, FILE_SPACE+ strFileName +CHECKEDIN_SUCCESSFULLY);
			} else if(UIUtil.isNotNullAndNotEmpty(strFormat) && strFormat.equals(CONSTANT_ZIP) && (strFileName.contains(EXT_SMALL_ZIP) || strFileName.contains(EXT_CAPITAL_ZIP))) {
				domDerivedObj.checkinFile(context, true, false, EMPTY, strFormat, strFileName, strFilePath);
				output.add(KEY_SUCCESS, FILE_SPACE+ strFileName +CHECKEDIN_SUCCESSFULLY);
			}
			else
				output.add(KEY_ERROR, FILE_FORMAT+strFormat+OR_FILE+strFileName+IS_NOT_SUPPORTED_FOR_CHECKIN_AT_DERIVED_OUTPUT + domDerivedObj.getName());
			
		}
		catch(Exception e){

			e.printStackTrace();
			output.add(KEY_ERROR, e.getMessage());

		}
   		 	
   	 }
   	 
    } else {
    
     hmMap.put(NAME, domDerivedObj.getInfo(context, NAME));
   	 sId = createObject(context,TYPE_DERIVEDOUTPUT_ENTITY,(String)hmMap.get(NAME)+STR_UNDERSCORE+(String)hmMap.get(REVISION),REV_DERIVEDOUTPUT,VPLM_PRIVATE,domDerivedObj);
       	try{	
			
			domDerivedObj = DomainObject.newInstance(context, sId);
			domDerivedObj.setOwner(context, strUserName);
			
			if(UIUtil.isNotNullAndNotEmpty(strUploadOptions) && strUploadOptions.contains(UPLOAD_ELYSIUM_STEP)) {
				strTempFileInfo = domDerivedObj.getInfo(context, SELECT_DERIVEDOUTPUT_ENTITY_DERIVEDOUTPUT_STREAM_MANIFEST);
				if(UIUtil.isNotNullAndNotEmpty(strTempFileInfo) && !strTempFileInfo.contains(ELYSIUM_FILE+strFileName)) {
					strTempFileInfo += PIPE + ELYSIUM_FILE+strFileName;
					domDerivedObj.setAttributeValue(context, ATTR_DERIVEDOUTPUT_ENTITY_DERIVEDOUTPUT_STREAM_MANIFEST, strTempFileInfo);
				}
				else if (UIUtil.isNullOrEmpty(strTempFileInfo)) {
					strTempFileInfo = ELYSIUM_FILE+strFileName;
					domDerivedObj.setAttributeValue(context, ATTR_DERIVEDOUTPUT_ENTITY_DERIVEDOUTPUT_STREAM_MANIFEST, strTempFileInfo);
				}
					
			}
			
			
			hmMap.put(NAME, domDerivedObj.getInfo(context, NAME));
			if(UIUtil.isNotNullAndNotEmpty(strFormat) && strFormat.equals(CONSTANT_3DXML) && (strFileName.contains(EXT_SMALL_3DXML) || strFileName.contains(EXT_CAPITAL_3DXML))) {
				domDerivedObj.checkinFile(context, true, false, EMPTY, strFormat, strFileName, strFilePath);
				output.add(KEY_SUCCESS, FILE_SPACE+ strFileName +CHECKEDIN_SUCCESSFULLY);
			}
			else if(UIUtil.isNotNullAndNotEmpty(strFormat) && strFormat.equals(STEP) && (strFileName.contains(EXT_STEP)  || strFileName.contains(EXT_STP))) {
				domDerivedObj.checkinFile(context, true, false, EMPTY, strFormat, strFileName, strFilePath);
				output.add(KEY_SUCCESS, FILE_SPACE+ strFileName +CHECKEDIN_SUCCESSFULLY);
			} else if(UIUtil.isNotNullAndNotEmpty(strFormat) && strFormat.equals(CONSTANT_STEP_XML) && (strFileName.contains(EXT_STEPX) || strFileName.contains(EXT_STPX))) {
				domDerivedObj.checkinFile(context, true, false, EMPTY, strFormat, strFileName, strFilePath);
				output.add(KEY_SUCCESS, FILE_SPACE+ strFileName +CHECKEDIN_SUCCESSFULLY);
	       	} else if(UIUtil.isNotNullAndNotEmpty(strFormat) && (strFormat.equals(FORMAT_GENERIC) || strFormat.equals(CONSTANT_TXT)) && (strFileName.contains(EXT_SMALL_TXT) || strFileName.contains(EXT_CAPITAL_TXT))) {
				domDerivedObj.checkinFile(context, true, false, EMPTY, strFormat, strFileName, strFilePath);
				output.add(KEY_SUCCESS, FILE_SPACE+ strFileName +CHECKEDIN_SUCCESSFULLY);
			} else if(UIUtil.isNotNullAndNotEmpty(strFormat) && strFormat.equals(CONSTANT_ZIP) && (strFileName.contains(EXT_SMALL_ZIP) || strFileName.contains(EXT_CAPITAL_ZIP))) {
				domDerivedObj.checkinFile(context, true, false, EMPTY, strFormat, strFileName, strFilePath);
				output.add(KEY_SUCCESS, FILE_SPACE+ strFileName +CHECKEDIN_SUCCESSFULLY);
			}
			else
				output.add(KEY_ERROR, FILE_FORMAT+strFormat+OR_FILE+strFileName+IS_NOT_SUPPORTED_FOR_CHECKIN_AT_DERIVED_OUTPUT + domDerivedObj.getName());
			
		}
		catch(Exception e){

			e.printStackTrace();
			output.add(KEY_ERROR, e.getMessage());

		}
   	 
    }
    
    String sContextUser = context.getUser();
	if(UIUtil.isNotNullAndNotEmpty(sContextUser) && sContextUser.equals(USER_AGENT))
		ContextUtil.popContext(context);
}

public void unzip(String zipFilePath, String destDirectoryPath) throws IOException {
    
	File destDir = new File(destDirectoryPath);
	if (!destDir.exists()) {
		destDir.mkdirs();
	}

	// Use try-with-resources to ensure the ZipFile is closed automatically
	try (ZipFile zipFile = new ZipFile(zipFilePath)) {
		Enumeration<? extends ZipEntry> entries = zipFile.entries();

		while (entries.hasMoreElements()) {
			ZipEntry entry = entries.nextElement();
			
			// Resolve entry path safely to protect against Zip Slip vulnerability
			Path resolvedPath = Paths.get(destDirectoryPath).resolve(entry.getName()).normalize();
			if (!resolvedPath.startsWith(Paths.get(destDirectoryPath).normalize())) {
				throw new IOException(MALICIOUS_ZIP_ENTRY_DETECTED + entry.getName());
			}

			if (entry.isDirectory()) {
				Files.createDirectories(resolvedPath);
			} else {
				// Create parent directories if they don't exist yet
				Files.createDirectories(resolvedPath.getParent());

				// Stream data using explicit buffer allocations
				try (InputStream is = new BufferedInputStream(zipFile.getInputStream(entry), BUFFER_SIZE);
					 BufferedOutputStream bos = new BufferedOutputStream(new FileOutputStream(resolvedPath.toFile()), BUFFER_SIZE)) {
					
					byte[] buffer = new byte[BUFFER_SIZE];
					int bytesRead;
					while ((bytesRead = is.read(buffer)) != -1) {
						bos.write(buffer, 0, bytesRead);
					}
				}
			}
		}
	}
}

public void extractFile(ZipInputStream zipIn, Path outPath) throws IOException {
    try (BufferedOutputStream bos = new BufferedOutputStream(new FileOutputStream(outPath.toFile()))) {
        byte[] bytesIn = new byte[BUFFER_SIZE];
        int read;
        while ((read = zipIn.read(bytesIn)) != -1) {
            bos.write(bytesIn, 0, read);
        }
    }
}

public void removeIPClassesFrom3DXMLFile(String strFileName, String strFilePath) throws Exception {
	String sFileLocation = null;
	String sFileLocationTemp = null;
	String strFileNameTemp = strFileName.replace(EXT_SMALL_3DXML, EXT_SMALL_ZIP);
	File directory = null;
	String sFileName = null;
	try {
		sFileLocation = strFilePath + FORWARD_SLASH + strFileName;
		sFileLocationTemp = strFilePath + FORWARD_SLASH + strFileNameTemp;
		directory = new File(strFilePath);
		if (!directory.exists()) {
			directory.mkdir();
		}
		
		File fileTempExcel = new File(sFileLocation); 
		File fileRenameExcel = new File(sFileLocationTemp); 
		boolean flag = fileTempExcel.renameTo(fileRenameExcel); 
		if (flag == true) { 
            
            unzip(sFileLocationTemp, strFilePath);
            
            
    		List<File> lFileList = getListOfFilesFromFolder(strFilePath);
    		
    		if ((lFileList != null)&& (lFileList.size() > 0)) {
	    		for (File file : lFileList) {
					sFileName = file.getName();
					if(sFileName!=null && (sFileName.contains(EXT_JSON) || sFileName.contains(EXT_SMALL_ZIP)) && file.exists() && !file.isDirectory()) {
						file.delete();
					}
				}
	    		
	    		Path sourceDir = Paths.get(strFilePath);
	    	    Path zipFile = Paths.get(strFilePath+File.separator+strFileNameTemp);
	    		
	    	    try (ZipOutputStream zs = new ZipOutputStream(Files.newOutputStream(zipFile))) {
	    	        Files.walk(sourceDir)
	    	            .filter(path -> !Files.isDirectory(path))
	    	            .forEach(path -> {
	    	                ZipEntry zipEntry = new ZipEntry(sourceDir.relativize(path).toString().replace(STR_BACKSLASH, FORWARD_SLASH));
	    	                try {
	    	                	if(!(path.getFileName().toString()).contains(EXT_SMALL_ZIP)) {
	    		                    zs.putNextEntry(zipEntry);
	    		                    Files.copy(path, zs);
	    		                    zs.closeEntry();
	    	                	}
	    	                } catch (IOException e) {
	    	                    System.err.println(FAILED_TO_ADD_FILE_TO_ZIP + path);
	    	                    e.printStackTrace();
	    	                }
	    	            });
	    	    }
	    	    System.out.println(ZIP_FILE_CREATED_AT + zipFile);
	    		
	    	    lFileList = getListOfFilesFromFolder(strFilePath);
	    	    if ((lFileList != null)&& (lFileList.size() > 0)) {
	    	    	for (File file : lFileList) {
						sFileName = file.getName();
						if(sFileName!=null && !sFileName.contains(strFileNameTemp) && file.exists() && !file.isDirectory()) {
							file.delete();
						}
					}
	    	    }
	    	    
	    	    fileTempExcel = new File(sFileLocationTemp); 
	    		fileRenameExcel = new File(sFileLocation); 
	    		flag = fileTempExcel.renameTo(fileRenameExcel); 
	    		if (flag == true) { 
	                System.out.println(FILE_SUCCESSFULLY_RENAMED_WITH_3DXML);
	    		} else { 
	                System.out.println(FILE_RENAME_OPERATION_FAILED_FOR_3DXML); 
	            }	
    		}
            
        } 
        else { 
            System.out.println(FILE_RENAME_OPERATION_FAILED_FOR_ZIP); 
        }
	
	}catch (Exception e) {
		e.printStackTrace();
	}
}

public List<File> getListOfFilesFromFolder(String sFolderLoc) throws Exception {
	File inputFolder = new File(sFolderLoc);
	List<File> lFileList = new ArrayList<File>();
	if ((inputFolder.exists()) && (inputFolder.isDirectory())) {
		File[] listOfFiles = inputFolder.listFiles();
		for (File file : listOfFiles) {
			if (file.isFile()) {
				lFileList.add(file);
			}
		}
	}
	return lFileList;
}

@SuppressWarnings({ RAW_TYPES, DEPRECATION })
public String generatePackageAttrAndManifest(Context context , Map<String, String> paramMap)  throws Exception {
	
	String sReturn = EMPTY;
	String strURL = EMPTY;
	String strFilePath = (String)paramMap.get(FILE_PATH);
	String strId = (String)paramMap.get(ID);
	String strName = (String)paramMap.get(NAME);
	
	if(UIUtil.isNotNullAndNotEmpty(strId) && UIUtil.isNotNullAndNotEmpty(strName) && strName.contains(CONSTANT_PKG)) {
		sReturn = preparePackageXMLAttributeAndManifestFiles(context,strId,strFilePath,PACKAGE_MANIFEST);
	} else {
		sReturn = preparePublicationXMLAttributeAndManifestFiles(context,strId,strFilePath,PUBLICATION_MANIFEST);
	}
	
	return sReturn;
	
}

public StringList getPublicationBusSelect() throws Exception {
	StringList objectSelects = new StringList();
	objectSelects.add(KEY_PHYSICALID);
    objectSelects.add(NAME);
    objectSelects.add(REVISION);
    objectSelects.add(OWNER);
    objectSelects.add(ORIGINATED);
    objectSelects.add(ORGANIZATION);
    objectSelects.add(PROJECT);
    objectSelects.add(DESCRIPTION);
    objectSelects.add(CURRENT);
    objectSelects.add(SELECT_ATTRIBUTE_TITLE);
    objectSelects.add(CURRENT_DOT_ACTUAL);
    objectSelects.add(STATE_RELEASED_ACTUAL_STR);
    objectSelects.add(STATE_FROZEN_ACTUAL_STR);
    objectSelects.add(TO_PROTECTED_ITEM_FROM_EXPORT_CONTROL_CLASS_NAME);
    objectSelects.add(TO_PROTECTED_ITEM_FROM_IP_CONTROL_CLASS_NAME);
    objectSelects.add(SELECT_END_EFFECTIVITY_DATE);
    objectSelects.add(SELECT_TDP_PACKAGE_LEVEL);
    objectSelects.add(SELECT_TDP_EXPORT_FORMATS);
    objectSelects.add(SELECT_TDP_PUBLICATION_BACK_GROUND_FILE_STATUS);
    objectSelects.add(SELECT_TDP_PUBLICATION_FILE_REMOVAL_DATE);
    objectSelects.add(SELECT_TDP_PACKAGE_PUBLICATION_SECURE_FILE_WITH_PASSWORD);
    objectSelects.add(SELECT_TDP_PUBLICATION_CONTAINS_IP_DATA);
    objectSelects.add(SELECT_BOE_TDP_PACKAGE_MANIFEST_FILE_NAME);
    objectSelects.add(SELECT_BOE_TDP_EXPORT_CONTROL);
    objectSelects.add(SELECT_BOE_TDP_IP_PROTECTION);
    objectSelects.add(SELECT_BOE_TDP_PROJECT_NAME);
    objectSelects.add(SELECT_BOE_TDP_ACKNOWLEDGE);
    objectSelects.add(SELECT_BOE_TDP_CREATION_DATE);
    objectSelects.add(SELECT_BOE_TDP_SENDER_FULL_NAME);
    objectSelects.add(SELECT_BOE_TDP_SENDER_ORGANIZATION_NAME);
    objectSelects.add(SELECT_BOE_TDP_SENDERS_ROLE);
    objectSelects.add(SELECT_BOE_TDP_SENDERS_EMAIL_ADDRESS);
    objectSelects.add(SELECT_BOE_TDP_SENDERS_PHONE_NUMBER);
    objectSelects.add(SELECT_BOE_TDP_RECEIVERS_FULL_NAME);
    objectSelects.add(SELECT_BOE_TDP_RECEIVERS_ORGANIZATION_NAME);
    objectSelects.add(SELECT_BOE_TDP_RECEIVERS_ROLE);
    objectSelects.add(SELECT_BOE_TDP_RECEIVERS_EMAIL_ADDRESS);
    objectSelects.add(SELECT_BOE_TDP_RECEIVERS_PHONE_NUMBER);
    objectSelects.add(SELECT_BOE_TDP_AUTHERS_FULL_NAME);
    objectSelects.add(SELECT_BOE_TDP_AUTHERS_ORGANAZATION_NAME);
    objectSelects.add(SELECT_BOE_TDP_AUTHERS_ROLE);
    objectSelects.add(SELECT_BOE_TDP_AUTHERS_EMAIL_ADDRESS);
    objectSelects.add(SELECT_BOE_TDP_AUTHERS_PHONE_NUMBER);
    objectSelects.add(SELECT_BOE_TDP_APPROVERS_FULL_NAME);
    objectSelects.add(SELECT_BOE_TDP_APPROVERS_ORGANIZATION_NAME);
    objectSelects.add(SELECT_BOE_TDP_APPROVERS_ROLE);
    objectSelects.add(SELECT_BOE_TDP_APPROVERS_EMAIL_ADDRESS);
    objectSelects.add(SELECT_BOE_TDP_APPROVERS_PHONE_NUMBER);
    objectSelects.add(SELECT_BOE_TDP_APPROVAL_DATE);
    objectSelects.add(SELECT_BOE_TDP_PACKAGE_NAME);
    objectSelects.add(TO_TDP_PACKAGE_PUBLICATION_FROM_NAME);
    objectSelects.add(SELECT_BOE_TDP_EXCHANGED_STATUS);
    objectSelects.add(SELECT_BOE_TDP_CONSUMING_APPLICATION);
    objectSelects.add(SELECT_BOE_TDP_RECEIVING_ORGANIZATION_NAME);
    objectSelects.add(TO_TDP_PACKAGE_PUBLICATION_FROM_ATTRIBUTE_BOE_TDP_RECEIVING_ORGANIZATION_NAME);
    objectSelects.add(TO_TDP_PACKAGE_PUBLICATION_FROM_ATTRIBUTE_BOE_TDP_CONSUMING_APPLICATION);
	objectSelects.add(TO_TDP_PACKAGE_PUBLICATION_FROM_ATTRIBUTE_BOE_TDP_MODEL_MANIFEST_TYPE);
    objectSelects.add(SELECT_BOE_TDP_MODEL_MANIFEST_TYPE);
    
    return objectSelects;
}


public String preparePublicationXMLAttributeAndManifestFiles(Context context, String strId, String strFilePath, String string) throws Exception {
	String sReturn = null;
	String strWhereQuery = null;
	MapList mlData = null;
	
	StringList objectSelects = new StringList();
	objectSelects.addAll(getPublicationBusSelect());
	
    DomainObject domObj = DomainObject.newInstance(context, strId);
    Map hmMap = domObj.getInfo(context, objectSelects);
    
    if(hmMap.get(TO_PROTECTED_ITEM_FROM_EXPORT_CONTROL_CLASS_NAME)!=null)
    	hmMap.put(EXPORT_CONTROL, hmMap.get(TO_PROTECTED_ITEM_FROM_EXPORT_CONTROL_CLASS_NAME).toString());
    else
    	hmMap.put(EXPORT_CONTROL, BOEING_INTELLECTUAL_PROPERTY);
    
    if(hmMap.get(TO_PROTECTED_ITEM_FROM_IP_CONTROL_CLASS_NAME)!=null)
    	hmMap.put(COPYRIGHT, hmMap.get(TO_PROTECTED_ITEM_FROM_IP_CONTROL_CLASS_NAME).toString());
    else
    	hmMap.put(COPYRIGHT, BOEING_INTELLECTUAL_PROPERTY);
    
    hmMap.put(LICENSE, JAXA);
    hmMap.put(VERSION_ID, hmMap.get(REVISION));
    hmMap.put(CREATION_DATE_FORMAT, MM_DD_YYYY);
    hmMap.put(RELEASE_DATE_FORMAT, MM_DD_YYYY);
    hmMap.put(APPROVAL_DATE_FORMAT, MM_DD_YYYY);
    hmMap.put(DEV_OS, UNIX);
    hmMap.put(DEV_TOOL, _3DX_PLM);
    
    sReturn = generateModelManifestFileAndCheckinToDerivedOutput(context,domObj,hmMap,null,strFilePath).toString();
		
	deleteFileAndFolder(strFilePath);
	
	return sReturn;
}

public String preparePackageXMLAttributeAndManifestFiles(Context context, String strId, String strFilePath, String string) throws Exception {
	String sReturn = null;
	String strWhereQuery = null;
	MapList mlData = null;
	
	StringList objectSelects = new StringList();
	objectSelects.add(KEY_PHYSICALID);
    objectSelects.add(NAME);
    objectSelects.add(REVISION);
    objectSelects.add(OWNER);
    objectSelects.add(ORIGINATED);
    objectSelects.add(ORGANIZATION);
    objectSelects.add(PROJECT);
    objectSelects.add(DESCRIPTION);
    objectSelects.add(CURRENT);
    objectSelects.add(SELECT_ATTRIBUTE_TITLE);
    objectSelects.add(CURRENT_DOT_ACTUAL);
    objectSelects.add(STATE_RELEASED_ACTUAL_STR);
    objectSelects.add(STATE_RELEASED_ACTUAL);
    objectSelects.add(STATE_FROZEN_ACTUAL);
    objectSelects.add(STATE_FROZEN_ACTUAL_STR);
    objectSelects.add(TO_PROTECTED_ITEM_FROM_EXPORT_CONTROL_CLASS_NAME);
    objectSelects.add(TO_PROTECTED_ITEM_FROM_IP_CONTROL_CLASS_NAME);
    objectSelects.add(SELECT_BOE_TDP_CONSUMING_APPLICATION);
    objectSelects.add(SELECT_BOE_TDP_RECEIVING_ORGANIZATION_NAME);
	objectSelects.add(TO_TDP_PACKAGE_PUBLICATION_FROM_ATTRIBUTE_BOE_TDP_MODEL_MANIFEST_TYPE);
    objectSelects.add(SELECT_BOE_TDP_MODEL_MANIFEST_TYPE);
    
    objectSelects.addAll(busSelectManifest());
    
    StringList relSelects = new StringList();
    relSelects.add(SELECT_TDP_PACKAGE_CONTENT_CONFIRMED_ON_IP_CLASSES);
    relSelects.add(SELECT_TDP_PACKAGE_CONTENT_ALLOW_TO_PUBLISH);
    
    relSelects.addAll(relSelect());
    
    MapList mlChildItem = null;
    ContextUtil.pushContext(context);
    DomainObject domObj = DomainObject.newInstance(context, strId);
    Map hmMap = domObj.getInfo(context, objectSelects);
    if(hmMap.get(TO_PROTECTED_ITEM_FROM_EXPORT_CONTROL_CLASS_NAME)!=null)
    	hmMap.put(EXPORT_CONTROL, hmMap.get(TO_PROTECTED_ITEM_FROM_EXPORT_CONTROL_CLASS_NAME).toString());
    else
    	hmMap.put(EXPORT_CONTROL, EAR99_OR_AT_ONLY);
    
    if(hmMap.get(TO_PROTECTED_ITEM_FROM_IP_CONTROL_CLASS_NAME)!=null)
    	hmMap.put(COPYRIGHT, hmMap.get(TO_PROTECTED_ITEM_FROM_IP_CONTROL_CLASS_NAME).toString());
    else
    	hmMap.put(COPYRIGHT, BOEING_PROPRIETARY);
    
    hmMap.put(LICENSE, JAXA);
    hmMap.put(VERSION_ID, hmMap.get(REVISION));
    hmMap.put(CREATION_DATE_FORMAT, MM_DD_YYYY);
    hmMap.put(RELEASE_DATE_FORMAT, MM_DD_YYYY);
    hmMap.put(APPROVAL_DATE_FORMAT, MM_DD_YYYY);
    hmMap.put(DEV_OS, UNIX);
    hmMap.put(DEV_TOOL, _3DX_PLM);
	
	
	objectSelects.add(FROM_BOE_DERIVED_OUTPUT_RELATIONSHIP_TO_PHYSICAL_ID);
	
	
	mlChildItem = domObj.getRelatedObjects(context, // context
			REL_PACKAGE_CONTENT, // relPatern
			DomainConstants.QUERY_WILDCARD, // typePattern
			objectSelects, // busSelects
			relSelects, // relSelects
			false, //
			true, //
			(short) 0, //
			EMPTY,
			EMPTY, 
			0);
			
	ContextUtil.popContext(context)	;		
	sReturn = generateModelManifestFileAndCheckinToDerivedOutput(context,domObj,hmMap,mlChildItem,strFilePath).toString();
		
	deleteFileAndFolder(strFilePath);
	
	
	return sReturn;
}


public StringList busSelectManifest() throws Exception {
	StringList objectSelects = new StringList();
	objectSelects.add("attribute[PLMEntity.V_Name]");
	objectSelects.add("attribute[PLMEntity.V_description]");
	objectSelects.add("attribute[BOE_VPMReferenceExt_01.BOE_CAGECodeOriginal]");
	objectSelects.add("attribute[BOE_VPMReferenceExt_01.BOE_CAGECodeCurrent]");
	objectSelects.add("attribute[BOE_VPMReferenceExt_01.BOE_DesignMaturityState]");
	objectSelects.add("attribute[BOE_VPMReferenceExt_01.BOE_ConfiguredVersion]");
	objectSelects.add("attribute[BOE_VPMReferenceExt_01.BOE_ReleaseDate]");
	objectSelects.add("attribute[BOE_VPMReferenceExt_02.BOE_WBSNumber]");
	objectSelects.add("attribute[BOE_VPMReferenceExt_02.BOE_WBSTitle]");
	objectSelects.add("attribute[EnterpriseExtension.V_PartNumber]");
	objectSelects.add("attribute[Export Control Warning Notice]");
	objectSelects.add("attribute[Destination Control Statement]");
	objectSelects.add("attribute[Data Rights Code]");
	objectSelects.add("attribute[Data Rights Expiration Date]");
	objectSelects.add("attribute[Data Rights Statement Text]");
	objectSelects.add("attribute[Originator]");
	objectSelects.add("attribute[Checkin Reason]");
	objectSelects.add("attribute[BOE_DocumentExt_CAGECode]");
	objectSelects.add("attribute[BOE_DocumentExt_WBS]");
	
	return objectSelects;
}

public StringList busSelect() throws Exception {
	StringList objectSelects = new StringList();
    objectSelects.add("attribute[BOE_VPMReferenceExt_Detail_STRUCT_01.BOE_IntendedUse]");
    objectSelects.add("attribute[BOE_VPMReferenceExt_Detail_STRUCT_01.BOE_SerialNumberControlled]");
    objectSelects.add("attribute[BOE_VPMReferenceExt_Detail_STRUCT_01.BOE_LotControlled]");
    objectSelects.add("attribute[BOE_VPMReferenceExt_Detail_STRUCT_01.BOE_UniqueIdentifier]");
    objectSelects.add("attribute[BOE_VPMReferenceExt_STDMAT02.BOE_STDMAT_ID]");
    objectSelects.add("attribute[BOE_VPMReferenceExt_STDMAT02.BOE_STDMAT_EXTRUSION_NUMBER]");
    objectSelects.add("attribute[BOE_VPMReferenceExt_STDMAT02.BOE_STDMAT_FIND_NO]");
    objectSelects.add("attribute[BOE_VPMReferenceExt_STDMAT02.BOE_STDMAT_WALL_THICKNESS]");
    objectSelects.add("attribute[BOE_VPMReferenceExt_STDMAT02.BOE_STDMAT_SHORT_TRANSVERSE]");
    objectSelects.add("attribute[BOE_VPMReferenceExt_STDMAT02.BOE_STDMAT_AREA]");
    objectSelects.add("attribute[BOE_VPMReferenceExt_STDMAT02.BOE_STDMAT_ADD_DESCR]");
    objectSelects.add("attribute[BOE_VPMReferenceExt_STDMAT02.BOE_STDMAT_LENGTH]");
    objectSelects.add("attribute[BOE_VPMReferenceExt_STDMAT02.BOE_STDMAT_VOLUME]");
    objectSelects.add("attribute[BOE_VPMReferenceExt_STDMAT02.BOE_STDMAT_LONGITUDINAL]");
    objectSelects.add("attribute[BOE_VPMReferenceExt_STDMAT02.BOE_STDMAT_WIDTH]");
    objectSelects.add("attribute[BOE_VPMReferenceExt_STDMAT02.BOE_STDMAT_ACROSS_FLATS_DIM]");
    objectSelects.add("attribute[BOE_VPMReferenceExt_STDMAT02.BOE_STDMAT_IN_DIAMETER]");
    objectSelects.add("attribute[BOE_VPMReferenceExt_STDMAT02.BOE_STDMAT_WEIGHT]");
    objectSelects.add("attribute[BOE_VPMReferenceExt_STDMAT02.BOE_STDMAT_OUT_DIAMETER]");
    objectSelects.add("attribute[BOE_VPMReferenceExt_STDMAT02.BOE_STDMAT_THICKNESS]");
    objectSelects.add("attribute[BOE_VPMReferenceExt_STDMAT02.BOE_STDMAT_UOM]");
    objectSelects.add("attribute[BOE_VPMReferenceExt_STDMAT02.BOE_STDMAT_QTY]");
    objectSelects.add("attribute[BOE_VPMReferenceExt_STDMAT02.BOE_STDMAT_PREFERRED_ALTERNATE]");
    objectSelects.add("attribute[BOE_VPMReferenceExt_STDMAT02.BOE_STDMAT_LONG_TRANSVERSE]");
    objectSelects.add("attribute[BOE_dsc_matref_ref_CoveringExt_STDMAT01.BOE_STDMAT_STANDARD_NUMBER]");
    objectSelects.add("attribute[BOE_dsc_matref_ref_CoveringExt_STDMAT01.BOE_STDMAT_COMP_DESCR]");
    objectSelects.add("attribute[BOE_dsc_matref_ref_CoveringExt_STDMAT01.BOE_STDMAT_COMP_CODE]");
    objectSelects.add("attribute[BOE_dsc_matref_ref_CoveringExt_STDMAT01.BOE_STDMAT_FINISH]");
    objectSelects.add("attribute[BOE_dsc_matref_ref_CoveringExt_STDMAT01.BOE_STDMAT_TYPE]");
    objectSelects.add("attribute[BOE_dsc_matref_ref_CoveringExt_STDMAT01.BOE_STDMAT_SIZE]");
    objectSelects.add("attribute[BOE_dsc_matref_ref_CoveringExt_STDMAT01.BOE_STDMAT_CLASSIFICATION_FORM]");
    objectSelects.add("attribute[BOE_dsc_matref_ref_CoveringExt_STDMAT01.BOE_STDMAT_SURF_CONDITION]");
    objectSelects.add("attribute[BOE_dsc_matref_ref_CoveringExt_STDMAT01.BOE_STDMAT_TEXTURE]");
    objectSelects.add("attribute[BOE_dsc_matref_ref_CoveringExt_STDMAT01.BOE_STDMAT_STYLE]");
    objectSelects.add("attribute[BOE_dsc_matref_ref_CoveringExt_STDMAT01.BOE_STDMAT_CLASS]");
    objectSelects.add("attribute[BOE_dsc_matref_ref_CoveringExt_STDMAT01.BOE_STDMAT_GRADE]");
    objectSelects.add("attribute[BOE_dsc_matref_ref_CoveringExt_STDMAT01.BOE_STDMAT_FORM]");
    objectSelects.add("attribute[BOE_dsc_matref_ref_CoveringExt_STDMAT01.BOE_STDMAT_MATL_PART_NUMBER]");
    objectSelects.add("attribute[BOE_dsc_matref_ref_CoveringExt_STDMAT01.BOE_STDMAT_ID]");
    objectSelects.add("attribute[BOE_dsc_matref_ref_CoveringExt_STDMAT01.BOE_STDMAT_GLOSS_LEVEL]");
    objectSelects.add("attribute[BOE_dsc_matref_ref_CoveringExt_STDMAT01.BOE_STDMAT_CFS_595]");
    objectSelects.add("attribute[BOE_dsc_matref_ref_CoveringExt_STDMAT01.BOE_STDMAT_COLOR]");
    objectSelects.add("attribute[BOE_dsc_matref_ref_CoveringExt_STDMAT01.BOE_STDMAT_BAC_COLOR_NUMBER]");
    objectSelects.add("attribute[BOE_dsc_matref_ref_CoveringExt_STDMAT01.BOE_STDMAT_MAX_THICKNESS]");
    objectSelects.add("attribute[BOE_dsc_matref_ref_CoveringExt_STDMAT01.BOE_STDMAT_MAX_DIAMETER]");
    objectSelects.add("attribute[BOE_dsc_matref_ref_CoveringExt_STDMAT01.BOE_STDMAT_FIBER]");
    objectSelects.add("attribute[BOE_dsc_matref_ref_CoveringExt_STDMAT01.BOE_STDMAT_GROUP]");
    objectSelects.add("attribute[BOE_dsc_matref_ref_CoveringExt_STDMAT01.BOE_STDMAT_CONDITION]");
    objectSelects.add("attribute[BOE_dsc_matref_ref_CoveringExt_STDMAT01.BOE_STDMAT_WEAVE]");
    objectSelects.add("attribute[BOE_dsc_matref_ref_CoreExt_STDMAT01.BOE_STDMAT_ID]");
    objectSelects.add("attribute[BOE_dsc_matref_ref_CoreExt_STDMAT01.BOE_STDMAT_BAC_COLOR_NUMBER]");
    objectSelects.add("attribute[BOE_dsc_matref_ref_CoreExt_STDMAT01.BOE_STDMAT_MAX_THICKNESS]");
    objectSelects.add("attribute[BOE_dsc_matref_ref_CoreExt_STDMAT01.BOE_STDMAT_MAX_DIAMETER]");
    objectSelects.add("attribute[BOE_dsc_matref_ref_CoreExt_STDMAT01.BOE_STDMAT_WEAVE]");
    objectSelects.add("attribute[BOE_dsc_matref_ref_CoreExt_STDMAT01.BOE_STDMAT_CLASS]");
    objectSelects.add("attribute[BOE_dsc_matref_ref_CoreExt_STDMAT01.BOE_STDMAT_CONDITION]");
    objectSelects.add("attribute[BOE_dsc_matref_ref_CoreExt_STDMAT01.BOE_STDMAT_TEXTURE]");
    objectSelects.add("attribute[BOE_dsc_matref_ref_CoreExt_STDMAT01.BOE_STDMAT_FIBER]");
    objectSelects.add("attribute[BOE_dsc_matref_ref_CoreExt_STDMAT01.BOE_STDMAT_SURF_CONDITION]");
    objectSelects.add("attribute[BOE_dsc_matref_ref_CoreExt_STDMAT01.BOE_STDMAT_GRADE]");
    objectSelects.add("attribute[BOE_dsc_matref_ref_CoreExt_STDMAT01.BOE_STDMAT_FINISH]");
    objectSelects.add("attribute[BOE_dsc_matref_ref_CoreExt_STDMAT01.BOE_STDMAT_GROUP]");
    objectSelects.add("attribute[BOE_dsc_matref_ref_CoreExt_STDMAT01.BOE_STDMAT_TYPE]");
    objectSelects.add("attribute[BOE_dsc_matref_ref_CoreExt_STDMAT01.BOE_STDMAT_STANDARD_NUMBER]");
    objectSelects.add("attribute[BOE_dsc_matref_ref_CoreExt_STDMAT01.BOE_STDMAT_FORM]");
    objectSelects.add("attribute[BOE_dsc_matref_ref_CoreExt_STDMAT01.BOE_STDMAT_COMP_CODE]");
    objectSelects.add("attribute[BOE_dsc_matref_ref_CoreExt_STDMAT01.BOE_STDMAT_STYLE]");
    objectSelects.add("attribute[BOE_dsc_matref_ref_CoreExt_STDMAT01.BOE_STDMAT_COMP_DESCR]");
    objectSelects.add("attribute[BOE_dsc_matref_ref_CoreExt_STDMAT01.BOE_STDMAT_SIZE]");
    objectSelects.add("attribute[BOE_dsc_matref_ref_CoreExt_STDMAT01.BOE_STDMAT_MATL_PART_NUMBER]");
    objectSelects.add("attribute[BOE_dsc_matref_ref_CoreExt_STDMAT01.BOE_STDMAT_CLASSIFICATION_FORM]");
    objectSelects.add("attribute[BOE_dsc_matref_ref_CoreExt_STDMAT01.BOE_STDMAT_GLOSS_LEVEL]");
    objectSelects.add("attribute[BOE_dsc_matref_ref_CoreExt_STDMAT01.BOE_STDMAT_CFS_595]");
    objectSelects.add("attribute[BOE_dsc_matref_ref_CoreExt_STDMAT01.BOE_STDMAT_COLOR]");
    objectSelects.add("attribute[BOE_VPMReferenceExt_STDPART01.BOE_STDPART_THREAD_CLASS]");
    objectSelects.add("attribute[BOE_VPMReferenceExt_STDPART01.BOE_STDPART_INSIDE_DIAMETER]");
    objectSelects.add("attribute[BOE_VPMReferenceExt_STDPART01.BOE_STDPART_MATERIAL]");
    objectSelects.add("attribute[BOE_VPMReferenceExt_STDPART01.BOE_STDPART_FINISH]");
    objectSelects.add("attribute[BOE_VPMReferenceExt_STDPART01.BOE_STDPART_DIAMETER]");
    objectSelects.add("attribute[BOE_VPMReferenceExt_STDPART01.BOE_STDPART_STANDARD_NUMBER]");
    objectSelects.add("attribute[BOE_VPMReferenceExt_STDPART01.BOE_STDPART_OUTSIDE_DIAMETER]");
    objectSelects.add("attribute[BOE_VPMReferenceExt_STDPART01.BOE_STDPART_THICKNESS]");
    objectSelects.add("attribute[BOE_VPMReferenceExt_STDPART01.BOE_STDPART_LENGTH]");
    objectSelects.add("attribute[BOE_VPMReferenceExt_STDPART01.BOE_STDPART_ANGLE]");
    objectSelects.add("attribute[BOE_VPMReferenceExt_STDPART01.BOE_STDPART_GRIP_LENGTH]");
    objectSelects.add("attribute[BOE_VPMReferenceExt_STDPART01.BOE_STDPART_HEAD_TYPE]");
    objectSelects.add("attribute[BOE_VPMReferenceExt_STDPART01.BOE_STDPART_NOMENCLATURE]");
    objectSelects.add("attribute[BOE_VPMReferenceExt_STDSHAREDSUPPORT01.BOE_STDSHAREDSUPPORT_NOMINAL_SIZE]");
    objectSelects.add("attribute[BOE_VPMReferenceExt_STDSHAREDSUPPORT01.BOE_STDSHAREDSUPPORT_MATERIAL_NAME]");
    objectSelects.add("attribute[BOE_VPMReferenceExt_02.BOE_WBSNumber]");
    objectSelects.add("attribute[BOE_VPMReferenceExt_02.BOE_WBSTitle]");
    objectSelects.add("attribute[BOE_VPMReferenceExt_01.BOE_CAGECodeOriginal]");
    objectSelects.add("attribute[BOE_VPMReferenceExt_01.BOE_CAGECodeCurrent]");
    objectSelects.add("attribute[BOE_VPMReferenceExt_01.BOE_DesignMaturityState]");
    objectSelects.add("attribute[BOE_VPMReferenceExt_01.BOE_ConfiguredVersion]");
    objectSelects.add("attribute[BOE_VPMReferenceExt_01.BOE_ReleaseDate]");
    objectSelects.add("attribute[BOE_InstallationExt_PDD_01.BOE_InstallationType]");
    objectSelects.add("attribute[BOE_InstallationExt_PDD_01.BOE_IntendedUse]");
    objectSelects.add("attribute[BOE_InstallationExt_PDD_01.BOE_SNS_IdentificationNumber]");
    objectSelects.add("attribute[BOE_InstallationExt_PDD_01.BOE_SNS_Description]");
    objectSelects.add("attribute[BOE_VPMReferenceExt_MetallicMachined_DM1_PDD_01.BOE_PD_MetallicMachinedComplexityCode]");
    objectSelects.add("attribute[BOE_VPMReferenceExt_MetallicMachined_DM1_PDD_01.BOE_PD_MetallicMachinedSizeCode]");
    objectSelects.add("attribute[BOE_VPMReferenceExt_MetallicMachined_DM1_PDD_01.BOE_PD_MetallicMachinedMfgCode]");
	objectSelects.add("attribute[BOE_VPMReferenceExt_Detail_PDD_01.BOE_DetailType]");
	objectSelects.add("attribute[BOE_VPMReferenceExt_Detail_STRUCT_01.BOE_DetailType]");
	objectSelects.add(TO_PROTECTED_ITEM_FROM_EXPORT_CONTROL_CLASS_NAME);
    objectSelects.add(TO_PROTECTED_ITEM_FROM_IP_CONTROL_CLASS_NAME);
	
	return objectSelects;
}

public StringList relSelect() throws Exception {
	StringList relSelects = new StringList();
    relSelects.add("attribute[BOE_VPMInstanceExt_01.BOE_WBSNumber]");
    relSelects.add("attribute[BOE_VPMInstanceExt_01.BOE_WBSTitle]");
    relSelects.add("attribute[BOE_VPMInstanceExt_01.BOE_InstanceStatus]");
    relSelects.add("attribute[BOE_VPMInstanceExt_STDMAT01.BOE_STDMAT_VOLUME]");
    relSelects.add("attribute[BOE_VPMInstanceExt_STDMAT01.BOE_STDMAT_LENGTH]");
    relSelects.add("attribute[BOE_VPMInstanceExt_STDMAT01.BOE_STDMAT_AREA]");
    relSelects.add("attribute[BOE_VPMInstanceExt_STDMAT01.BOE_STDMAT_LONGITUDINAL]");
    relSelects.add("attribute[BOE_VPMInstanceExt_STDMAT01.BOE_STDMAT_ADD_DESCR]");
    relSelects.add("attribute[BOE_VPMInstanceExt_STDMAT01.BOE_STDMAT_MAX_SHORT_TRANSVERSE]");
    relSelects.add("attribute[BOE_VPMInstanceExt_STDMAT01.BOE_STDMAT_LONG_TRANSVERSE]");
    relSelects.add("attribute[BOE_VPMInstanceExt_STDMAT01.BOE_STDMAT_MAX_DIAMETER]");
    relSelects.add("attribute[BOE_VPMInstanceExt_STDMAT01.BOE_STDMAT_MAX_THICKNESS]");
    relSelects.add("attribute[BOE_VPMInstanceExt_STDMAT01.BOE_STDMAT_EXTRUSION_NUMBER]");
    relSelects.add("attribute[BOE_VPMInstanceExt_STDMAT01.BOE_STDMAT_SHORT_TRANSVERSE]");
    
    return relSelects;
}
public String prepareXMLAttributeFiles(Context context, String strType, String strData,String strFilePath,String strManifest) throws Exception {
	String sReturn = null;
	JsonObject outputXML = null;
	JsonObject outputManifest = null;
	StringList slListData = FrameworkUtil.split(strData, "\n");
	StringList slListEachData = null;
	String strWhereQuery = null;
	String strVault = null;
	int iListDataSize = slListData.size();
	MapList mlData = null;
	
	StringList objectSelects = new StringList();
	objectSelects.add(KEY_PHYSICALID);
    objectSelects.add(NAME);
    objectSelects.add(REVISION);
    objectSelects.add(OWNER);
    objectSelects.add(ORIGINATED);
    objectSelects.add("attribute[PLMEntity.V_Name]");
    objectSelects.add(SELECT_ATTRIBUTE_TITLE);
	
    
    StringList relSelects = new StringList();
    relSelects.add(DomainConstants.SELECT_RELATIONSHIP_ID);
    relSelects.add(DomainConstants.SELECT_LEVEL);
    
    MapList mlChildItem = null;
    DomainObject domObj = null;
    Map hmMap = null;
    String strId = null;
	for(int i=1;i<iListDataSize;i++) {
		slListEachData = FrameworkUtil.split(slListData.elementAt(i), "\t");
		if(slListEachData.elementAt(2).equals("VPMReference")) {
			strWhereQuery = "name=='"+slListEachData.elementAt(0)+"'";
			strVault = "vplm";
		}
		else {
			strWhereQuery = "attribute[Title]=='"+slListEachData.elementAt(0)+"'";
			strVault = VAULT_ESERVICE_PRODUCTION;
		}
		ContextUtil.pushContext(context, USER_AGENT,DomainConstants.EMPTY_STRING, DomainConstants.EMPTY_STRING);
		mlData = DomainObject.findObjects(context, 
				slListEachData.elementAt(2), 
                QUERY_WILDCARD, 
                slListEachData.elementAt(1), 
                QUERY_WILDCARD, 
                strVault, 
                strWhereQuery, 
                false, 
                objectSelects);
		
		ContextUtil.popContext(context);
		objectSelects.add("to[VPMInstance].from.physicalid");
		objectSelects.add("to[VPMInstance].from.name");
		objectSelects.add("to[VPMRepInstance].from.physicalid");
		objectSelects.add("to[VPMRepInstance].from.name");
		
		if(mlData!=null && !mlData.isEmpty()){
			hmMap = (Map)mlData.get(0);
			strId = (String)hmMap.get(KEY_PHYSICALID);
			domObj = DomainObject.newInstance(context, strId);			
			outputXML = generateXMLFileAndCheckinToDerivedOutput(context,domObj,hmMap,strFilePath,slListEachData,strType);
		}
		
		sReturn = outputXML.toString();
		
	}
	
	return sReturn;
}

public JsonObject generateXMLFileAndCheckinToDerivedOutput(Context context, DomainObject domObj, Map hmMap,String strFilePath,StringList slListEachData, String strType) throws Exception {
	JsonObjectBuilder output = Json.createObjectBuilder();
	DomainObject domDerivedObj = null;
	try {
		 
         StringList objectSelects = new StringList();
         objectSelects.add(KEY_PHYSICALID);
         
         StringList relSelects = new StringList();
         relSelects.add(DomainConstants.SELECT_RELATIONSHIP_ID);
         StringBuilder sb = new StringBuilder();
         sb.append("Part Number,Major Revision,Part Type,Export Type,DerivedOutput ID,Include Configured Product");
         sb.append("\n");
         sb.append(hmMap.get(NAME)).append(",").append(hmMap.get(REVISION)).append(",").append(hmMap.get(TYPE)).append(",");
         if(UIUtil.isNotNullAndNotEmpty(strType) && strType.contains(CONSTANT_STEP_XML))
        	 sb.append("stepxml").append(",");
         else if(UIUtil.isNotNullAndNotEmpty(strType) && strType.contains(STEP))
        	 sb.append("step").append(",");
         else
        	 sb.append("3dxml").append(",");
         
         File file = new File(strFilePath+"/Part_Information_"+(String)hmMap.get(NAME)+EXT_SMALL_TXT);
         String strUser = context.getUser();
         ContextUtil.pushContext(context, USER_AGENT,DomainConstants.EMPTY_STRING, DomainConstants.EMPTY_STRING);
         MapList mlDocItem = domObj.getRelatedObjects(context, // context
					REL_BOE_DERIVEDOUTPUT_RELATIONSHIP, // relPatern
					TYPE_DERIVEDOUTPUT_ENTITY, // typePattern
					objectSelects, // busSelects
					relSelects, // relSelects
					false, //
					true, //
					(short) 1, //
					EMPTY,
					EMPTY, 
					0);
         
         updateExchangeStatusDeatils(context, mlDocItem,  sb,  slListEachData, file, domDerivedObj, hmMap, strFilePath,  strUser, domObj);
         ContextUtil.popContext(context);
         output.add(KEY_SUCCESS,"Sucessfully generated the XML file for the Part : "+(String)hmMap.get(NAME)+" as derived output.");
         
	}catch(Exception e) {
		output.add(KEY_ERROR,"Failed to generat the XML file for the Part : "+(String)hmMap.get(NAME)+" as derived output.");
		e.printStackTrace();
	}
	
	return output.build();
}

private void updateExchangeStatusDeatils(Context context,MapList mlDocItem, StringBuilder sb, StringList slListEachData,File file,DomainObject domDerivedObj,Map hmMap,String strFilePath, String strUser,DomainObject domObj) throws Exception {
	
    String sId = null;
    StringList slDel = new StringList();
    StringList slWaive = new StringList();
    StringList slExclude = new StringList();
    
    StringList slDelN = new StringList();
    StringList slWaiveN = new StringList();
    StringList slExcludeN = new StringList();
    String isConfiguredPart = CONSTANT_NO;
    if(mlDocItem!=null && !mlDocItem.isEmpty()) {
   	 Map hmDoc = (Map)mlDocItem.get(0);
   	 sId = (String)hmDoc.get(KEY_PHYSICALID);
   	 
   	 if(UIUtil.isNotNullAndNotEmpty(sId)) {
       	 sb.append(sId);
       	 sb.append(",");
       	 
       	 if(UIUtil.isNotNullAndNotEmpty((String)slListEachData.elementAt(3)))
       		 slDel.addAll(FrameworkUtil.split((String)slListEachData.elementAt(3), PIPE));
       	 
       	 if(UIUtil.isNotNullAndNotEmpty((String)slListEachData.elementAt(4)))
       		 slWaive.addAll(FrameworkUtil.split((String)slListEachData.elementAt(4), PIPE));
       	 
       	 if(UIUtil.isNotNullAndNotEmpty((String)slListEachData.elementAt(5)))
       		 slExclude.addAll(FrameworkUtil.split((String)slListEachData.elementAt(5), PIPE));
       	
       	 if(UIUtil.isNotNullAndNotEmpty((String)slListEachData.elementAt(6)))
       		 slDelN.addAll(FrameworkUtil.split((String)slListEachData.elementAt(6), PIPE));
       	 
       	 if(UIUtil.isNotNullAndNotEmpty((String)slListEachData.elementAt(7)))
       		 slWaiveN.addAll(FrameworkUtil.split((String)slListEachData.elementAt(7), PIPE));
       	 
       	 if(UIUtil.isNotNullAndNotEmpty((String)slListEachData.elementAt(8)))
       		 slExcludeN.addAll(FrameworkUtil.split((String)slListEachData.elementAt(8), PIPE));
       	 
       	 if(UIUtil.isNotNullAndNotEmpty((String)slListEachData.elementAt(9)))
       		 isConfiguredPart = (String)slListEachData.elementAt(9);
       	
       	 sb.append(isConfiguredPart);
       	 strPartInfoFile = sb.toString();
       	 
       	 if (file.exists() && file.isFile()) {
	        	 try (BufferedWriter writer = new BufferedWriter(new FileWriter(file,true))) {
					    writer.append(sb);
					    writer.newLine();
				 }
       	 } else {
       		 try (BufferedWriter writer = new BufferedWriter(new FileWriter(file,true))) {
					    writer.append(sb);
					    writer.newLine();
				 }
       	 }
       	 domDerivedObj = DomainObject.newInstance(context, sId);
       	 domDerivedObj.checkinFile(context, true, false, EMPTY, "Input", "Part_Information_"+ (String)hmMap.get(NAME)+EXT_SMALL_TXT, strFilePath);
       	 
       	 updateExchangeStatusOnParts(context,slDel,slWaive,slExclude);
       	 updateExchangeStatusOnPartsInstance(context,slDelN,slWaiveN,slExcludeN);
   	 }
   	 
    } else {
   	 
   	 sId = createObject(context,TYPE_DERIVEDOUTPUT_ENTITY,(String)hmMap.get(NAME)+STR_UNDERSCORE+(String)hmMap.get(REVISION),REV_DERIVEDOUTPUT,VPLM_PRIVATE,domObj);
   	 sb.append(sId);
   	 sb.append(",");
   	 
   	 if(UIUtil.isNotNullAndNotEmpty((String)slListEachData.elementAt(3)))
   		 slDel.addAll(FrameworkUtil.split((String)slListEachData.elementAt(3), PIPE));
   	 
   	 if(UIUtil.isNotNullAndNotEmpty((String)slListEachData.elementAt(4)))
   		 slWaive.addAll(FrameworkUtil.split((String)slListEachData.elementAt(4), PIPE));
   	 
   	 if(UIUtil.isNotNullAndNotEmpty((String)slListEachData.elementAt(5)))
   		 slExclude.addAll(FrameworkUtil.split((String)slListEachData.elementAt(5), PIPE));
   	
   	 if(UIUtil.isNotNullAndNotEmpty((String)slListEachData.elementAt(6)))
   		 slDelN.addAll(FrameworkUtil.split((String)slListEachData.elementAt(6), PIPE));
   	 
   	 if(UIUtil.isNotNullAndNotEmpty((String)slListEachData.elementAt(7)))
   		 slWaiveN.addAll(FrameworkUtil.split((String)slListEachData.elementAt(7), PIPE));
   	 
   	 if(UIUtil.isNotNullAndNotEmpty((String)slListEachData.elementAt(8)))
   		 slExcludeN.addAll(FrameworkUtil.split((String)slListEachData.elementAt(8), PIPE));
   	 
   	 if(UIUtil.isNotNullAndNotEmpty((String)slListEachData.elementAt(9)))
   		 isConfiguredPart = (String)slListEachData.elementAt(9);
   	 
   	 sb.append(isConfiguredPart);
   	 strPartInfoFile = sb.toString();
   	 
   	 try (BufferedWriter writer = new BufferedWriter(new FileWriter(file))) {
			    writer.append(sb);
		 }
   	 domDerivedObj = DomainObject.newInstance(context, sId);
   	 domDerivedObj.checkinFile(context, true, false, EMPTY, "Input", "Part_Information_"+ (String)hmMap.get(NAME)+EXT_SMALL_TXT, strFilePath);
   	 domDerivedObj.setOwner(context, strUser);
   	 
   	 updateExchangeStatusOnParts(context,slDel,slWaive,slExclude);
   	 updateExchangeStatusOnPartsInstance(context,slDelN,slWaiveN,slExcludeN);
    }
}

public void updateExchangeStatusOnPartsInstance(Context context, StringList slDelN, StringList slWaiveN, StringList slExcludeN) throws Exception {
	DomainRelationship domRelPartObj = null;
	
	
	StringList slRelSelect = new StringList(DomainRelationship.SELECT_NAME);
	String[] args = new String[1];
	int slSize = 0;
	String sId = null;
	String relName = null;
	MapList ml = null;
	
	if(slDelN!=null && !slDelN.isEmpty()) {
		slSize = slDelN.size();
		for(int i=0;i<slSize;i++) {
			sId = slDelN.get(i);
			if(UIUtil.isNotNullAndNotEmpty(sId)) {
				domRelPartObj = new DomainRelationship(sId);
				args[0] = sId;
				ml = domRelPartObj.getInfo(context, args, slRelSelect);
				relName = (String) ((Map)ml.get(0)).get(DomainRelationship.SELECT_NAME);
				
				if(relName.equals("VPMInstance")) {
					addInterface(context,sId,"BOEVPMInstanceJBDTAExt","Connection","VPMInstance");
					domRelPartObj.setAttributeValue(context, "BOEVPMInstanceJBDTAExt.BOEInst_Delegate_Action", "2");
				} else if(relName.equals("VPMRepInstance")) {
					addInterface(context,sId,"BOEVPMRepInstanceJBDTAExt","Connection","VPMRepInstance");
					domRelPartObj.setAttributeValue(context, "BOEVPMRepInstanceJBDTAExt.BOERepInst_Delegate_Action", "2");
				}
			}
		}
	}
	
	if(slWaiveN!=null && !slWaiveN.isEmpty()) {
		slSize = slWaiveN.size();
		for(int i=0;i<slSize;i++) {
			sId = slWaiveN.get(i);
			if(UIUtil.isNotNullAndNotEmpty(sId)) {
				domRelPartObj = new DomainRelationship(sId);
				args[0] = sId;
				ml = domRelPartObj.getInfo(context, args, slRelSelect);
				relName = (String) ((Map)ml.get(0)).get(DomainRelationship.SELECT_NAME);
				
				if(relName.equals("VPMInstance")) {
					addInterface(context,sId,"BOEVPMInstanceJBDTAExt","Connection","VPMInstance");
					domRelPartObj.setAttributeValue(context, "BOEVPMInstanceJBDTAExt.BOEInst_Delegate_Action", "1");
				} else if(relName.equals("VPMRepInstance")) {
					addInterface(context,sId,"BOEVPMRepInstanceJBDTAExt","Connection","VPMRepInstance");
					domRelPartObj.setAttributeValue(context, "BOEVPMRepInstanceJBDTAExt.BOERepInst_Delegate_Action", "1");
				}
			}
		}
	}
	
	if(slExcludeN!=null && !slExcludeN.isEmpty()) {
		slSize = slExcludeN.size();
		for(int i=0;i<slSize;i++) {
			sId = slExcludeN.get(i);
			if(UIUtil.isNotNullAndNotEmpty(sId)) {
				domRelPartObj = new DomainRelationship(sId);
				args[0] = sId;
				ml = domRelPartObj.getInfo(context, args, slRelSelect);
				relName = (String) ((Map)ml.get(0)).get(DomainRelationship.SELECT_NAME);
				
				if(relName.equals("VPMInstance")) {
					addInterface(context,sId,"BOEVPMInstanceJBDTAExt","Connection","VPMInstance");
					domRelPartObj.setAttributeValue(context, "BOEVPMInstanceJBDTAExt.BOEInst_Delegate_Action", "3");
				} else if(relName.equals("VPMRepInstance")) {
					addInterface(context,sId,"BOEVPMRepInstanceJBDTAExt","Connection","VPMRepInstance");
					domRelPartObj.setAttributeValue(context, "BOEVPMRepInstanceJBDTAExt.BOERepInst_Delegate_Action", "3");
				}
			}
		}
	}
	
}

public void updateExchangeStatusOnParts(Context context, StringList slDel, StringList slWaive, StringList slExclude) throws Exception {
	DomainObject domPartObj = null;
	
	int slSize = 0;
	String sId = null;
	if(slDel!=null && !slDel.isEmpty()) {
		slSize = slDel.size();
		for(int i=0;i<slSize;i++) {
			sId = slDel.get(i);
			if(UIUtil.isNotNullAndNotEmpty(sId)) {
				domPartObj = DomainObject.newInstance(context, sId);
				if(domPartObj.isKindOf(context, "VPMReference")) {
					addInterface(context,sId,"BOEVPMReferenceJBDTAExt",null,null);
					domPartObj.setAttributeValue(context, "BOEVPMReferenceJBDTAExt.BOERef_Delegate_Action", "2");
				} else if(domPartObj.isKindOf(context, "VPMRepReference")) {
					addInterface(context,sId,"BOEVPMRepReferenceJBDTAExt",null,null);
					domPartObj.setAttributeValue(context, "BOEVPMRepReferenceJBDTAExt.BOERepRef_Delegate_Action", "2");
				}
			}
		}
	}
	
	if(slWaive!=null && !slWaive.isEmpty()) {
		slSize = slWaive.size();
		for(int i=0;i<slSize;i++) {
			sId = slWaive.get(i);
			if(UIUtil.isNotNullAndNotEmpty(sId)) {
				domPartObj = DomainObject.newInstance(context, sId);
				if(domPartObj.isKindOf(context, "VPMReference")) {
					addInterface(context,sId,"BOEVPMReferenceJBDTAExt",null,null);
					domPartObj.setAttributeValue(context, "BOEVPMReferenceJBDTAExt.BOERef_Delegate_Action", "1");
				} else if(domPartObj.isKindOf(context, "VPMRepReference")) {
					addInterface(context,sId,"BOEVPMRepReferenceJBDTAExt",null,null);
					domPartObj.setAttributeValue(context, "BOEVPMRepReferenceJBDTAExt.BOERepRef_Delegate_Action", "1");
				}
			}
		}
	}
	
	if(slExclude!=null && !slExclude.isEmpty()) {
		slSize = slExclude.size();
		for(int i=0;i<slSize;i++) {
			sId = slExclude.get(i);
			if(UIUtil.isNotNullAndNotEmpty(sId)) {
				domPartObj = DomainObject.newInstance(context, sId);
				if(domPartObj.isKindOf(context, "VPMReference")) {
					addInterface(context,sId,"BOEVPMReferenceJBDTAExt",null,null);
					domPartObj.setAttributeValue(context, "BOEVPMReferenceJBDTAExt.BOERef_Delegate_Action", "3");
				} else if(domPartObj.isKindOf(context, "VPMRepReference")) {
					addInterface(context,sId,"BOEVPMRepReferenceJBDTAExt",null,null);
					domPartObj.setAttributeValue(context, "BOEVPMRepReferenceJBDTAExt.BOERepRef_Delegate_Action", "3");
				}
			}
		}
	}
	
}

public void addInterface(Context context, String strObjectId, String strInterfaceName) throws Exception {
	try {
			DomainObject domObject = null;
			BusinessInterfaceList busIntList = null;
		
			domObject = DomainObject.newInstance(context, strObjectId);
			busIntList = domObject.getBusinessInterfaces(context, true);
			if (!checkIfInterfaceExists(busIntList, strInterfaceName)) {
				domObject.addBusinessInterface(context, new BusinessInterface(strInterfaceName, context.getVault()));
			} 

	} catch (Exception ex) {
		ex.printStackTrace();
	}
}


public void addInterface(Context context, String strObjectId, String strInterfaceName,String strConnection,String relName) throws Exception {
	try {
		DomainObject domObject = null;
		DomainRelationship domRelPartObj = null;
		BusinessInterfaceList busIntList = null;
		
		if(UIUtil.isNotNullAndNotEmpty(strConnection)) {
			domRelPartObj = DomainRelationship.newInstance(context, strObjectId);
			busIntList = domRelPartObj.getBusinessInterfaces(context, true);
		}
		else {	
			domObject = DomainObject.newInstance(context, strObjectId);
			busIntList = domObject.getBusinessInterfaces(context, true);
		}
		
		if (UIUtil.isNullOrEmpty(strConnection) && UIUtil.isNullOrEmpty(relName)) {
			if (!checkIfInterfaceExists(busIntList, strInterfaceName)) {
				domObject.addBusinessInterface(context, new BusinessInterface(strInterfaceName, context.getVault()));
			} 
		} else {
			if (!checkIfInterfaceExists(busIntList, strInterfaceName)) {
				System.out.println("adding interface " + strInterfaceName + " to connection: " + relName);
				domRelPartObj.addBusinessInterface(context, new BusinessInterface(strInterfaceName, context.getVault()));
			} 
		}

	} catch (Exception ex) {
		ex.printStackTrace();
	}
}

public boolean checkIfInterfaceExists(BusinessInterfaceList busIntList, String strInterfacename) {
	boolean blnExists = false;
	for (int i = 0; i < busIntList.size(); i++) {

		if (busIntList.get(i).toString().equalsIgnoreCase(strInterfacename)) {
			blnExists = true;
			break;
		}
	}
	return blnExists;
}

public String getDisplayName(Context context, String strObjectId) throws Exception {
	return getDisplayName(context, new DomainObject(strObjectId));
}

public String getDisplayName(Context context, DomainObject domObject) throws Exception {
	return domObject.getInfo(context, DomainConstants.SELECT_TYPE) + ", "
			+ domObject.getInfo(context, DomainConstants.SELECT_NAME) + ", "
			+ domObject.getInfo(context, DomainConstants.SELECT_REVISION);
}

public String convertDomSourceToString(DOMSource source) throws Exception {
	StringWriter writer = new StringWriter();
    StreamResult result = new StreamResult(writer);
    TransformerFactory tf = TransformerFactory.newInstance();
    Transformer transformer;
    try {
        transformer = tf.newTransformer();
        transformer.setOutputProperty(OutputKeys.INDENT, STR_YES);
        transformer.setOutputProperty("{http://xml.apache.org/xslt}indent-amount", "2");
        transformer.transform(source, result);
    } catch (TransformerException e) {
        e.printStackTrace();
        return EMPTY; // Or throw a custom exception
    }
    return writer.toString();
}



public String prepaireZipFile(Context context, String strFilePath, Map hmMap, String sFileNameTem, Boolean isAllowed) throws Exception {

    String sFileNameTemp = null;

    if (((String) hmMap.get(NAME)).contains(CONSTANT_PUB)) {
        sFileNameTemp = sFileNameTem + STR_UNDERSCORE + (String) hmMap.get(NAME) + EXT_SMALL_ZIP;
        arrangeFilesOnSubDirectories(context, strFilePath, sFileNameTem, isAllowed);
    } else {
        sFileNameTemp = sFileNameTem + EXT_SMALL_ZIP;
    }

    sFileNameTemp = sFileNameTemp.replaceAll("[\\\\/:*?\"<>|]", "");
    String sFileName = sFileNameTemp;

    Path sourceDir = Paths.get(strFilePath);
    Path zipFile = Paths.get(strFilePath + File.separator + sFileName);

    // The name of the zip being created — used to skip it during the walk
    final String targetZipName = zipFile.getFileName().toString();
    final String mapName = (String) hmMap.get(NAME);
    final boolean isValidMap = mapName != null && (mapName.contains(CONSTANT_PKG) || mapName.contains(CONSTANT_PUB));

    // Use a manually iterated walk so IOExceptions are propagated properly
    // (a lambda forEach wraps them in UncheckedIOException and swallows stack details).
    // 256 KB buffer — efficient for both small and large (1 GB+) files.
    final byte[] buffer = new byte[BUFFER_SIZE];

    try (OutputStream fos = Files.newOutputStream(zipFile);
         BufferedOutputStream bos = new BufferedOutputStream(fos, BUFFER_SIZE);
         ZipOutputStream zs = new ZipOutputStream(bos)) {

        // BEST_SPEED trades compression ratio for CPU time — much faster on large files
        zs.setLevel(Deflater.BEST_SPEED);

        try (Stream<Path> fileStream = Files.walk(sourceDir)) {
            for (Path path : (Iterable<Path>) fileStream::iterator) {

                if (Files.isDirectory(path) || path.equals(sourceDir)) continue; // skip directories and the root source dir itself

                String fileName = path.getFileName().toString();

                // Skip the target zip itself to prevent infinite loop / corruption
                if (fileName.contains(targetZipName) || !isValidMap) continue;

                String entryName = sourceDir.relativize(path).toString().replace(STR_BACKSLASH, FORWARD_SLASH);

                boolean alreadyCompressed = isAlreadyCompressedFormat(fileName);
                ZipEntry zipEntry = new ZipEntry(entryName);
                if (alreadyCompressed) {
                    // Pre-set size and CRC so ZipOutputStream can write STORED without buffering the whole entry
                    long fileSize = Files.size(path);
                    zipEntry.setMethod(ZipEntry.STORED);
                    zipEntry.setSize(fileSize);
                    zipEntry.setCompressedSize(fileSize);
                    CRC32 crc = new CRC32();
                    try (InputStream crcIn = new BufferedInputStream(Files.newInputStream(path), BUFFER_SIZE)) {
                        byte[] crcBuf = new byte[BUFFER_SIZE];
                        int n;
                        while ((n = crcIn.read(crcBuf)) >= 0) crc.update(crcBuf, 0, n);
                    }
                    zipEntry.setCrc(crc.getValue());
                }
                zs.putNextEntry(zipEntry);

                // BufferedInputStream reduces read() system-call overhead on large files
                try (InputStream fis = new BufferedInputStream(Files.newInputStream(path), BUFFER_SIZE)) {
                    int length;
                    while ((length = fis.read(buffer)) >= 0) {
                        zs.write(buffer, 0, length);
                    }
                }
                zs.closeEntry();
            }
        }
    }

    System.out.println(ZIP_FILE_CREATED_AT + zipFile);

    return strFilePath + PIPE + sFileName;
}

/**
 * Moves a file from {@code source} to {@code destination}, replacing any existing file.
 * <p>
 * Strategy:
 * <ol>
 *   <li>Try a regular {@link Files#move} with {@link StandardCopyOption#REPLACE_EXISTING} — the JVM
 *       maps this to a rename/renameat syscall on the same filesystem (O(1), zero data I/O).</li>
 *   <li>If that fails with {@link IOException} (e.g. truly cross-device), fall back to a
 *       {@link FileChannel#transferTo} zero-copy stream followed by a source delete.
 *       This handles files of any size efficiently on any OS.</li>
 * </ol>
 * Note: ATOMIC_MOVE is intentionally avoided here because on Windows it throws
 * AtomicMoveNotSupportedException for cross-directory moves even on the same drive,
 * which would always trigger the slower fallback path.
 *
 * @param source      the file to move
 * @param destination the target path (parent directory must exist)
 * @throws IOException if the copy, move, or delete fails
 */
private void moveFileSafe(Path source, Path destination) throws IOException {
    try {
        // Fast path: rename on same filesystem — O(1), no data copied
        Files.move(source, destination, StandardCopyOption.REPLACE_EXISTING);
    } catch (IOException ex) {
        // Cross-device fallback: zero-copy channel transfer then delete source
        try (FileChannel src = FileChannel.open(source, StandardOpenOption.READ);
             FileChannel dst = FileChannel.open(destination,
                     StandardOpenOption.CREATE,
                     StandardOpenOption.WRITE,
                     StandardOpenOption.TRUNCATE_EXISTING)) {
            long size = src.size();
            long transferred = 0;
            while (transferred < size) {
                transferred += src.transferTo(transferred, size - transferred, dst);
            }
        }
        Files.delete(source); // only delete after copy succeeded
    }
}

/**
 * Returns true for file formats that are already compressed or encrypted and
 * would not shrink meaningfully under DEFLATE. Storing these entries raw
 * (ZipEntry.STORED) skips the compression CPU cost entirely — the single
 * largest speedup for CAD/model data packages.
 */
private boolean isAlreadyCompressedFormat(String fileName) {
    if (fileName == null) return false;
    String lower = fileName.toLowerCase();
    return lower.endsWith(EXT_SMALL_ZIP)
        || lower.endsWith(EXT_SMALL_3DXML)  // 3DXML is internally a ZIP-based format
        || lower.endsWith(MDZIP_EXTENSION)  // Cameo/MagicDraw — ZIP-based
        || lower.endsWith(EXT_STP)
        || lower.endsWith(EXT_STPX)
        || lower.endsWith(EXT_STEP)
        || lower.endsWith(EXT_STEPX)
        || lower.endsWith(".sscrisk")
        || lower.endsWith(".jpg")
        || lower.endsWith(".jpeg")
        || lower.endsWith(".png")
        || lower.endsWith(".gif");
}

private void arrangeFilesOnSubDirectories(Context context, String strFilePath, String sFileNameTem, Boolean isAllowed) throws Exception {
	File directoryView = null;
	File directorySource = null;
	try {
		List<File> lFileList = getListOfFilesFromFolder(strFilePath);
		
		String strFile = null;
		Path sourcePath = null;
		Path destinationPath = null;
        
        File rootDir = new File(strFilePath);
        
        if (rootDir.exists() && rootDir.isDirectory()) {
            deleteExtractedSubfolders(rootDir);
            System.out.println("Process completed.");
        } else {
            System.out.println("Invalid directory path.");
        }
        
        directoryView = new File(strFilePath+"/views");
		if (!directoryView.exists()) {
			directoryView.mkdir();
		}
		
		directorySource = new File(strFilePath+"/sources");
		if (!directorySource.exists()) {
			directorySource.mkdir();
		}
		
		String strPartName = null;
		if ((lFileList != null)&& (lFileList.size() > 0)) {
    		for (File file : lFileList) {
    			strFile = file.getName();
    			
				if(strFile!=null && (strFile.contains(EXT_SMALL_3DXML) || strFile.contains(EXT_SMALL_TXT) || strFile.contains(MDZIP_EXTENSION) || strFile.contains(EXT_STP) || strFile.contains(EXT_STPX) || strFile.contains(EXT_STEP) || strFile.contains(EXT_STEPX) || (strFile.contains(".sscrisk") || slDocFiles.contains(strFile)) || (strFile.contains(EXT_SMALL_ZIP) && strFile.contains("prd-")) || (strFile.contains(EXT_SMALL_ZIP) && strFile.contains("mass-"))) && file.exists() && !file.isDirectory() && !strFile.contains("DigitalDataPackage") && !strFile.contains("CADManifest") && !strFile.contains("ArchitectureManifest_") && !strFile.contains("BehavioralManifest_") && !strFile.contains("RequirementsManifest_") && !strFile.contains("_PackageManifest")) {
					
					if(strFile!=null && strFile.contains(EXT_SMALL_TXT)){
						 try {
							 file.delete();
						} catch (Exception e) {
							e.printStackTrace();
						}
					} 
					else {
				        
					sourcePath = Paths.get(strFilePath+FORWARD_SLASH+strFile); // Replace with your source file path
						destinationPath = Paths.get(strFilePath+"/sources" + FORWARD_SLASH + strFile); // Replace with your destination file path
						
						try {
							moveFileSafe(sourcePath, destinationPath);
							System.out.println("File moved successfully from " + sourcePath + " to " + destinationPath);
						} catch (IOException e) {
							System.err.println("Error moving file: " + e.getMessage());
							e.printStackTrace();
						}
					
					}
					
				} else if (strFile!=null && strFile.contains(".html")) {
					
					sourcePath = Paths.get(strFilePath+FORWARD_SLASH+strFile); // Replace with your source file path
			        destinationPath = Paths.get(strFilePath+"/views" + FORWARD_SLASH + strFile); // Replace with your destination file path

			        try {
			            // Attempt atomic rename first; fall back to buffered copy+delete for cross-device moves
			            moveFileSafe(sourcePath, destinationPath);
			            System.out.println("File moved successfully from " + sourcePath + " to " + destinationPath);
			        } catch (IOException e) {
			            System.err.println("Error moving file: " + e.getMessage());
			            e.printStackTrace();
			        }
					
				} else if (strFile!=null && strFile.contains(XML_EXTENSION) && (strFile.contains("CADManifest") || strFile.contains("ArchitectureManifest_") || strFile.contains("RequirementsManifest_") || strFile.contains("_PackageManifest") || strFile.contains("BehavioralManifest_") || strFile.contains("Part_"))) {
					 try {
						 file.delete();
			        } catch (Exception e) {
			            e.printStackTrace();
			        }
				}
    		}
		}
		BOE_DigitalDataPackageMerger.read_Manifest_Contents(strFilePath);
		getAllXSDFiles(context, strFilePath,isAllowed);
		getLogoFiles(context, strFilePath);
		BOE_XmlValidator.ValidationResult validationResult = BOE_XmlValidator.xmlManifestValidation(strFilePath);
		isXMLValidated = validationResult.isValid();
		xsdValidationReport = validationResult.getReport();
	}catch (Exception e) {
		e.printStackTrace();
	}
	
}


private void getLogoFiles(Context context, String strFilePath) throws Exception {
	try {
		
		Path sourceDir = Paths.get("/opt/ds/tomees/webapps_3DSpace/3dspace/webapps/BOE3DXMLExtrator/boeingLogo"); 
        Path targetDir = Paths.get(strFilePath+"/views");
        copyDirectory(sourceDir, targetDir);
		
	}catch (Exception e) {
		e.printStackTrace();
	}
	
}

private void getAllXSDFiles(Context context, String strFilePath,Boolean isAllowed) throws Exception {
	try {
		Path sourceDir = null;
		Path targetDir = null;
		
			sourceDir = Paths.get("/opt/ds/tomees/webapps_3DSpace/3dspace/webapps/BOE3DXMLExtrator/xsdFiles");
			targetDir = Paths.get(strFilePath);
		    copyDirectory(sourceDir, targetDir);
			sourceDir = Paths.get("/opt/ds/tomees/webapps_3DSpace/3dspace/webapps/BOE3DXMLExtrator/xsdFilesMDzip");
			targetDir = Paths.get(strFilePath);
			copyDirectory(sourceDir, targetDir);
		
	}catch (Exception e) {
		e.printStackTrace();
	}
	
}

private void copyDirectory(Path source, Path target) throws IOException {
    Files.walkFileTree(source, new SimpleFileVisitor<Path>() {
        @Override
        public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs) throws IOException {
            Path newTargetDir = target.resolve(source.relativize(dir));
            Files.createDirectories(newTargetDir);
            return FileVisitResult.CONTINUE;
        }

        @Override
        public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) throws IOException {
            Path dest = target.resolve(source.relativize(file));
            // Use channel-based transfer: maps to sendfile/TransmitFile (zero-copy) on
            // most OSes — much faster than Files.copy for many small XSD/logo files.
            try (FileChannel src = FileChannel.open(file, StandardOpenOption.READ);
                 FileChannel dst = FileChannel.open(dest,
                         StandardOpenOption.CREATE,
                         StandardOpenOption.WRITE,
                         StandardOpenOption.TRUNCATE_EXISTING)) {
                long size = src.size();
                long transferred = 0;
                while (transferred < size) {
                    transferred += src.transferTo(transferred, size - transferred, dst);
                }
            }
            return FileVisitResult.CONTINUE;
        }

        @Override
        public FileVisitResult visitFileFailed(Path file, IOException exc) throws IOException {
            System.err.println("Failed to visit file: " + file + " - " + exc.getMessage());
            return FileVisitResult.CONTINUE;
        }
    });
}

/**
 * Create Object.
 * @param context
 * @param type,name,rev,vault,policy
 * @return String
 * @throws Exception
 */

public String createObject(Context context , String strType,String strName,String strRev,String strPolicy,DomainObject domObj) throws Exception{
	String DOBusId = null;
	String strResult =null;
	try{	
		String mQLCommand = "add bus $1 $2 $3 policy $4 composer $5 composition $6";
		
		strResult = MqlUtil.mqlCommand(context, mQLCommand, TYPE_DERIVEDOUTPUT_ENTITY, strName, strRev, strPolicy, domObj.getObjectId(), REL_BOE_DERIVEDOUTPUT_RELATIONSHIP);
		
		mQLCommand = "pri bus $1 $2 $3 select physicalid dump";
		
		DOBusId = MqlUtil.mqlCommand(context, mQLCommand, TYPE_DERIVEDOUTPUT_ENTITY, strName, strRev);
		
	}
	catch(Exception e){

		e.printStackTrace();

	}
	return DOBusId;
}

/**
 * Create Object.
 * @param context
 * @param type,name,rev,vault,policy
 * @return String
 * @throws Exception
 */

public String createJobObject(Context context , String strType,String strName,String strRev,String strPolicy,String strVault) throws Exception{
	String DOBusId = null;
	String strResult =null;
	try{	
		String mQLCommand = "add bus $1 $2 $3 policy $4 vault $5";
		
		strResult = MqlUtil.mqlCommand(context, mQLCommand, "ENODerivedOutputJob", strName, strRev, strPolicy, strVault);
		
		mQLCommand = "pri bus $1 $2 $3 select physicalid dump";
		
		DOBusId = MqlUtil.mqlCommand(context, mQLCommand, "ENODerivedOutputJob", strName, strRev);
		
	}
	catch(Exception e){

		e.printStackTrace();

	}
	return DOBusId;
}

public void deleteFileAndFolder(String sFilePath) throws IOException {
	try {
		
        File fFileDirectory = new File(sFilePath);
        if(fFileDirectory.isDirectory() && fFileDirectory.exists()) {
	        fFileDirectory.setReadable(true, false);
	        fFileDirectory.setExecutable(true, false);
	        fFileDirectory.setWritable(true, false);
	        FileUtils.cleanDirectory(fFileDirectory); //clean out directory
	        FileUtils.forceDelete(fFileDirectory); //delete directory
        }
    } catch (Exception e) {
    	System.out.println("IOException in deleteFileAndFolder : {}"+e.getMessage());
    } 
}


public void addSubElementToNodeManifest(Context context, Document doc, Element rootElement,String nodeName, Map hmMap,MapList mlChildItem,StringList slPartsName, String strFilePath) throws Exception {
	try {
         //Appending sub element to the root element
         Element modelPart = doc.createElement(nodeName);
         
         modelPart.setAttribute("xmlns", "");
         
         rootElement.appendChild(modelPart);
         //GTC_GDA
         appendExportControl(doc,hmMap,modelPart);
         appendIP(doc,hmMap,modelPart);
         appendObjectID(doc,hmMap,modelPart);
         appendSpecial(doc,hmMap,modelPart);
         appendRAA(context,doc,hmMap,modelPart);
         appendVersion(doc,hmMap,modelPart);
         appendDate(doc,hmMap,modelPart);
         
         
         modelPart = doc.createElement("IntegrationAndExecution");
         modelPart.setAttribute("xmlns", "");
         rootElement.appendChild(modelPart);
         
         appendDevEnvironment(doc,hmMap,modelPart);
         appendModel(doc,hmMap,modelPart);
         appendConsumer(doc,hmMap,modelPart);
         appendExecutionType(doc,hmMap,modelPart);
         appendModelingAndTestingChecks(doc,hmMap,modelPart);
         
         modelPart = doc.createElement("TranslationQuality");
         modelPart.setAttribute("xmlns", "");
         rootElement.appendChild(modelPart);
         appendTranslationQuality(doc,hmMap,modelPart);
         
         modelPart = doc.createElement("PhysicsContentAndUsage");
         modelPart.setAttribute("xmlns", "");
         rootElement.appendChild(modelPart);
         appendPhysicsContentAndUsage(doc,hmMap,modelPart);
         
         modelPart = doc.createElement("ModelUnitsAndAttributes");
         modelPart.setAttribute("xmlns", "");
         rootElement.appendChild(modelPart);
         appendModelUnitsAndAttributes(doc,hmMap,modelPart);
        
         modelPart = doc.createElement("CADState");
         modelPart.setAttribute("xmlns", "");
         rootElement.appendChild(modelPart);
         appendCADState(doc,hmMap,modelPart);
          
         modelPart = doc.createElement("PartsList");
         modelPart.setAttribute("xmlns", "");
         rootElement.appendChild(modelPart);
         appendPartsList(context,doc,hmMap,modelPart,mlChildItem,strFilePath,slPartsName);
         
	}catch(Exception e) {
		e.printStackTrace();
	}
	
}

public void appendPartsList(Context context,Document doc, Map hmMap, Element modelPart, MapList mlChildItem,String strFilePath,StringList slPartsName) throws Exception {
	try {
		Element elemTemp = null;
		Element elemTemp2 = null;
		Element elemTemp3 = null;
		Element elemTemp4 = null;
		Element elemTemp5 = null;
		Element parentNode = null;
		DomainObject object = null;
		Map map1 = null;
		Map map2 = null;
		
		StringList objectSelects = new StringList();
		objectSelects.add(KEY_PHYSICALID);
	    objectSelects.add(NAME);
	    objectSelects.add(REVISION);
	    objectSelects.add("to[VPMInstance].from.physicalid");
	    objectSelects.add("to[VPMRepInstance].from.physicalid");
	    objectSelects.add(ORIGINATED);
	    objectSelects.add("attribute[PLMEntity.V_Name]");
	    
	    
	    StringList relSelects = new StringList();
	    relSelects.add(DomainConstants.SELECT_RELATIONSHIP_ID);
	    relSelects.add(DomainConstants.SELECT_LEVEL);
	    
	    String isPartDocReqSpec = null;
	    ContextUtil.pushContext(context);
	    MapList mlItem = null;
	    DomainObject domObj = null;
	    String sChildId = null;
	    Map<String,Element> hmAllElem = new HashMap<String,Element>();
		for(int i=0;i<mlChildItem.size();i++) {
			map1 = (Map)mlChildItem.get(i);
			domObj = DomainObject.newInstance(context, (String)map1.get(KEY_PHYSICALID));
			
			if(domObj.isKindOf(context, "VPMReference"))
			{
				isPartDocReqSpec = "Part";
				elemTemp = doc.createElement("Part");
				elemTemp2 = doc.createElement("Item");
				elemTemp2.setTextContent((String)map1.get(NAME));
		        elemTemp.appendChild(elemTemp2);
		        
		        elemTemp3 = doc.createElement("ItemID");
		        elemTemp3.setTextContent((String)map1.get(KEY_PHYSICALID));
		        elemTemp.appendChild(elemTemp3);
		        
		        elemTemp4 = doc.createElement("Quantity");
		        elemTemp4.setTextContent("1");
		        elemTemp.appendChild(elemTemp4);
			} 
			else if(domObj.isKindOf(context, "Document"))
			{
				isPartDocReqSpec = "Document";
				elemTemp = doc.createElement("Document");
				elemTemp2 = doc.createElement("Item");
				elemTemp2.setTextContent((String)map1.get(NAME));
		        elemTemp.appendChild(elemTemp2);
		        
		        elemTemp3 = doc.createElement("ItemID");
		        elemTemp3.setTextContent((String)map1.get(KEY_PHYSICALID));
		        elemTemp.appendChild(elemTemp3);
		        
		        elemTemp4 = doc.createElement("Quantity");
		        elemTemp4.setTextContent("1");
		        elemTemp.appendChild(elemTemp4);
				
			}
			else if(domObj.isKindOf(context, "Requirement Specification"))
			{
				isPartDocReqSpec = "RequirementSpecification";
				elemTemp = doc.createElement("RequirementSpecification");
				elemTemp2 = doc.createElement("Item");
				elemTemp2.setTextContent((String)map1.get(NAME));
		        elemTemp.appendChild(elemTemp2);
		        
		        elemTemp3 = doc.createElement("ItemID");
		        elemTemp3.setTextContent((String)map1.get(KEY_PHYSICALID));
		        elemTemp.appendChild(elemTemp3);
		        
		        elemTemp4 = doc.createElement("Quantity");
		        elemTemp4.setTextContent("1");
		        elemTemp.appendChild(elemTemp4);
				
			}
	        modelPart.appendChild(elemTemp);
	        
	        
		    mlItem = domObj.getRelatedObjects(context, // context
					"VPMInstance,VPMRepInstance", // relPatern
					DomainConstants.QUERY_WILDCARD, // typePattern
					objectSelects, // busSelects
					relSelects, // relSelects
					false, //
					true, //
					(short) 0, //
					EMPTY,
					EMPTY, 
					0);
			
			
			if(mlItem.size()>0) {
			    for (int ii = 0; ii < mlItem.size(); ii++) {
			    	map2 = (Map)mlItem.get(ii);
			    	addAllAttributesOfChildPartsOnModelManifest(doc, modelPart, map2);
			    } 
			} 
			
			if(UIUtil.isNotNullAndNotEmpty((String)map1.get(FROM_BOE_DERIVED_OUTPUT_RELATIONSHIP_TO_PHYSICAL_ID)) && isPartDocReqSpec.equals("Part")) {
				object = DomainObject.newInstance(context, (String)map1.get(FROM_BOE_DERIVED_OUTPUT_RELATIONSHIP_TO_PHYSICAL_ID));
				checkoutPartsDerivedOutFiles(context,object,strFilePath,slPartsName,(String)map1.get(FROM_BOE_DERIVED_OUTPUT_RELATIONSHIP_TO_PHYSICAL_ID));
				
			} else {
				if(isPartDocReqSpec.equals("Document")) {
					checkoutPartsDerivedOutFiles(context,domObj,strFilePath,slPartsName,"Document");
				} else if(isPartDocReqSpec.equals("RequirementSpecification")) {
					
					mlItem = domObj.getRelatedObjects(context, // context
							"Reference Document", // relPatern
							DomainConstants.QUERY_WILDCARD, // typePattern
							objectSelects, // busSelects
							relSelects, // relSelects
							false, //
							true, //
							(short) 0, //
							EMPTY,
							EMPTY, 
							0);
					
					if(mlItem.size()>0) {
					    for (int ii = 0; ii < mlItem.size(); ii++) {
					    	map2 = (Map)mlItem.get(ii);
					    	domObj = DomainObject.newInstance(context, (String)map2.get(KEY_PHYSICALID));
					    	checkoutPartsDerivedOutFiles(context,domObj,strFilePath,slPartsName,"RequirementSpecification");
					    } 
					} 
					
					
					
				}
			}
			
			
		}
		ContextUtil.popContext(context);
		
	} catch(Exception e) {
		e.printStackTrace();
	}
	
}


private void addAllAttributesOfChildPartsOnModelManifest(Document doc, Element modelPart, Map map1) throws Exception {
	try {
		
		Element elemTemp = null;
		Element elemTemp2 = null;
		Element elemTemp3 = null;
		Element elemTemp4 = null;
		
		elemTemp = doc.createElement("Part");
		
		elemTemp2 = doc.createElement("Item");
		elemTemp2.setTextContent((String)map1.get(NAME));
        elemTemp.appendChild(elemTemp2);
        
        elemTemp3 = doc.createElement("ItemID");
        elemTemp3.setTextContent((String)map1.get(KEY_PHYSICALID));
        elemTemp.appendChild(elemTemp3);
        
        elemTemp4 = doc.createElement("Quantity");
        elemTemp4.setTextContent("1");
        elemTemp.appendChild(elemTemp4);
        
        modelPart.appendChild(elemTemp);
		
	}catch(Exception e) {
		e.printStackTrace();
	}
	
}



public void addPartToOnModelManifest(Document doc, Map<String, Element> hmAllElem,MapList mlItem) throws Exception {
	try {
		Element elemTemp = null;
		Element elemTemp2 = null;
		Element elemTemp3 = null;
		Element elemTemp4 = null;
		Element elemTemp5 = null;
		Element parentNode = null;
		DomainObject object = null;
		Map map1 = null;
		Map map2 = null;
		String sChildId = null;
		if(mlItem.size()>0) {
		    for (int ii = 0; ii < mlItem.size(); ii++) {
		    	map2 = (Map)mlItem.get(ii);
		      if ((String)map2.get("to[VPMInstance].from.physicalid") == "" || (String)map2.get("to[VPMInstance].from.physicalid") == null) {
		        sChildId = (String)map2.get("to[VPMRepInstance].from.physicalid");
		      } else {
		        sChildId = (String)map2.get("to[VPMInstance].from.physicalid");
		      } 
		      
		      if(UIUtil.isNotNullAndNotEmpty(sChildId)) {
			      parentNode = (Element)hmAllElem.get(sChildId);
			      if(parentNode!=null) {
			    	  elemTemp2 = doc.createElement("Item");
					  elemTemp2.setTextContent((String)map2.get(NAME));
					  parentNode.appendChild(elemTemp2);
				        
				      elemTemp3 = doc.createElement("ItemID");
				      elemTemp3.setTextContent((String)map2.get(KEY_PHYSICALID));
				      parentNode.appendChild(elemTemp3);
				        
				      elemTemp4 = doc.createElement("Quantity");
				      elemTemp4.setTextContent("1");
				      parentNode.appendChild(elemTemp4);
				      addAllAttributesOfPartsOnModelManifest(doc, parentNode, map2, hmAllElem);
		      	}
		      }
		    } 
		} 
	}catch(Exception e) {
		e.printStackTrace();
	}
	
}

public void addAllAttributesOfPartsOnModelManifest(Document doc, Element parentNode, Map map1,Map<String, Element> hmAllElem) throws Exception {
	try {
		
		Element parts = doc.createElement("Part");
		parentNode.appendChild(parts);
	    hmAllElem.put((String)map1.get(KEY_PHYSICALID), parts);
	}catch(Exception e) {
		e.printStackTrace();
	}
	
}



public void appendCADState(Document doc, Map hmMap, Element modelPart) throws Exception {
	try {
		
		Element elemTemp2 = doc.createElement("CodeAnnAttrState");
		elemTemp2.setTextContent("N/A");
		modelPart.appendChild(elemTemp2);
		
		Element elemTemp3 = doc.createElement("CodeGeometryState");
		elemTemp3.setTextContent("N/A");
		modelPart.appendChild(elemTemp3);
		
		Element elemTemp4 = doc.createElement("CodeMaturityState");
		elemTemp4.setTextContent("N/A");
		modelPart.appendChild(elemTemp4);
		
		Element elemTemp5 = doc.createElement("ProcurementType");
		elemTemp5.setTextContent("N/A");
		modelPart.appendChild(elemTemp5);
		
	} catch(Exception e) {
		e.printStackTrace();
	}
	
}



public void appendModelUnitsAndAttributes(Document doc, Map hmMap, Element modelPart) throws Exception {
	try {
		
		Element elemTemp2 = doc.createElement("GeometricScale");
		elemTemp2.setTextContent(EMPTY);
		modelPart.appendChild(elemTemp2);
		
		Element elemTemp3 = doc.createElement("LengthUnits");
		elemTemp3.setTextContent(EMPTY);
		modelPart.appendChild(elemTemp3);
		
		Element elemTemp4 = doc.createElement("MassUnits");
		elemTemp4.setTextContent(EMPTY);
		modelPart.appendChild(elemTemp4);
		
		Element elemTemp5 = doc.createElement("DensityUnits");
		elemTemp5.setTextContent(EMPTY);
		modelPart.appendChild(elemTemp5);
		
		Element elemTemp6 = doc.createElement("Material");
		elemTemp6.setTextContent(EMPTY);
		modelPart.appendChild(elemTemp6);
		
		
	} catch(Exception e) {
		e.printStackTrace();
	}
	
}



public void appendPhysicsContentAndUsage(Document doc, Map hmMap, Element modelPart) throws Exception {
	try {
		
		Element elemTemp2 = doc.createElement("Dimension");
		elemTemp2.setTextContent(EMPTY);
		modelPart.appendChild(elemTemp2);
		
		Element elemTemp3 = doc.createElement("Causality");
		elemTemp3.setTextContent(EMPTY);
		modelPart.appendChild(elemTemp3);
		
		Element elemTemp4 = doc.createElement("PhysicsDomain");
		elemTemp4.setTextContent(EMPTY);
		modelPart.appendChild(elemTemp4);
		
		Element elemTemp5 = doc.createElement("Environment");
		elemTemp5.setTextContent(EMPTY);
		modelPart.appendChild(elemTemp5);
		
		Element elemTemp6 = doc.createElement("ValidityRange");
		elemTemp6.setTextContent(EMPTY);
		modelPart.appendChild(elemTemp6);
		
		Element elemTemp7 = doc.createElement("Fidelity");
		
		Element elemTemp8 = doc.createElement("NeglectedPhenomena");
		elemTemp8.setTextContent(EMPTY);
		elemTemp7.appendChild(elemTemp8);
		
		Element elemTemp9 = doc.createElement("RepresentedPhenomena");
		elemTemp9.setTextContent(EMPTY);
		elemTemp7.appendChild(elemTemp9);
		modelPart.appendChild(elemTemp7);
		
		Element elemTemp10 = doc.createElement("TimeScale");
		elemTemp10.setTextContent(EMPTY);
		modelPart.appendChild(elemTemp10);
		
		Element elemTemp11 = doc.createElement("Linearity");
		elemTemp11.setTextContent("false");
		modelPart.appendChild(elemTemp11);
		
		Element elemTemp12 = doc.createElement("ModelTypeUsage");
		elemTemp12.setTextContent(EMPTY);
		modelPart.appendChild(elemTemp12);
		
		
	} catch(Exception e) {
		e.printStackTrace();
	}
	
}



public void appendTranslationQuality(Document doc, Map hmMap, Element modelPart) throws Exception {
	try {
		
		
		Element elemTemp2 = doc.createElement("TranslationTool");
		elemTemp2.setTextContent(EMPTY);
		modelPart.appendChild(elemTemp2);
		
		Element elemTemp3 = doc.createElement("NativeFormat");
		elemTemp3.setTextContent(EMPTY);
		modelPart.appendChild(elemTemp3);
		
		Element elemTemp4 = doc.createElement("TranslationQualityTest");
		Element elemTemp5 = doc.createElement("ComplianceTest");
		
		Element elemTemp6 = doc.createElement("Tool");
		elemTemp6.setTextContent(EMPTY);
		elemTemp5.appendChild(elemTemp6);
		
		Element elemTemp7 = doc.createElement("Result");
		elemTemp7.setTextContent("N/A");
		elemTemp5.appendChild(elemTemp7);
		
		Element elemTemp8 = doc.createElement("Errors");
		elemTemp8.setTextContent(EMPTY);
		elemTemp5.appendChild(elemTemp8);
		
		Element elemTemp9 = doc.createElement(LINKED_DOCUMENT);
		elemTemp9.setTextContent(EMPTY);
		elemTemp5.appendChild(elemTemp9);
		
		Element elemTemp10 = doc.createElement("Comment");
		elemTemp10.setTextContent(EMPTY);
		elemTemp5.appendChild(elemTemp10);
		elemTemp4.appendChild(elemTemp5);
		
		Element elemTemp11 = doc.createElement("ModelContentTest");
		
		elemTemp6 = doc.createElement("Tool");
		elemTemp6.setTextContent(EMPTY);
		elemTemp11.appendChild(elemTemp6);
		
		elemTemp7 = doc.createElement("Result");
		elemTemp7.setTextContent("N/A");
		elemTemp11.appendChild(elemTemp7);
		
		elemTemp8 = doc.createElement("Errors");
		elemTemp8.setTextContent(EMPTY);
		elemTemp11.appendChild(elemTemp8);
		
		elemTemp9 = doc.createElement(LINKED_DOCUMENT);
		elemTemp9.setTextContent(EMPTY);
		elemTemp11.appendChild(elemTemp9);
		
		elemTemp10 = doc.createElement("Comment");
		elemTemp10.setTextContent(EMPTY);
		elemTemp11.appendChild(elemTemp10);
		elemTemp4.appendChild(elemTemp11);
		modelPart.appendChild(elemTemp4);
		
	} catch(Exception e) {
		e.printStackTrace();
	}
	
}

public void appendModel(Document doc, Map hmMap, Element modelPart) throws Exception {
	try {
		
		Element elemTemp = doc.createElement("Model");
		
        modelPart.appendChild(elemTemp);
		
	} catch(Exception e) {
		e.printStackTrace();
	}
}

public void appendConsumer(Document doc, Map hmMap, Element modelPart) throws Exception {
	try {
		Element elemTemp = doc.createElement("Consumer");
		
		Element elemTemp2 = doc.createElement("Organization");
		elemTemp2.setTextContent((String)hmMap.get(SELECT_BOE_TDP_RECEIVING_ORGANIZATION_NAME));
        elemTemp.appendChild(elemTemp2);
        
        Element elemTemp3 = doc.createElement("ConsumingApplication");
        elemTemp3.setTextContent("3DX 2026x");
        elemTemp.appendChild(elemTemp3);
        
		modelPart.appendChild(elemTemp);
	} catch(Exception e) {
		e.printStackTrace();
	}
}

public void appendExecutionType(Document doc, Map hmMap, Element modelPart) throws Exception {
	try {
		Element elemTemp = doc.createElement("ExecutionType");
		
		Element elemTemp2 = doc.createElement("TargetEnvironment");
		Element elemTemp3 = doc.createElement("TargetOS");
		Element elemTemp4 = doc.createElement("TargetCompiler");
		Element elemTemp5 = doc.createElement("TargetTol");
		Element elemTemp6 = doc.createElement("TargetLanguage");
		Element elemTemp7 = doc.createElement("CPUNumber");
		Element elemTemp8 = doc.createElement("RAMSize");
		elemTemp3.setTextContent(EMPTY);
		elemTemp4.setTextContent(EMPTY);
		elemTemp5.setTextContent(EMPTY);
		elemTemp6.setTextContent(EMPTY);
		elemTemp7.setTextContent(EMPTY);
		elemTemp8.setTextContent(EMPTY);
		elemTemp2.appendChild(elemTemp3);
		elemTemp2.appendChild(elemTemp4);
		elemTemp2.appendChild(elemTemp5);
		elemTemp2.appendChild(elemTemp6);
		elemTemp2.appendChild(elemTemp7);
		elemTemp2.appendChild(elemTemp8);
        elemTemp.appendChild(elemTemp2);
        
		modelPart.appendChild(elemTemp);
	} catch(Exception e) {
		e.printStackTrace();
	}
}

public void appendModelingAndTestingChecks(Document doc, Map hmMap, Element modelPart) throws Exception {
	try {
		Element elemTemp = doc.createElement("ModelingAndTestingChecks");
		
		Element elemTemp2 = doc.createElement("Checks");
		elemTemp2.setTextContent(EMPTY);
		elemTemp.appendChild(elemTemp2);
		modelPart.appendChild(elemTemp);
		
	} catch(Exception e) {
		e.printStackTrace();
	}
}


public void appendDevEnvironment(Document doc, Map hmMap, Element modelPart) throws Exception {
	try {
		Element elemTemp = doc.createElement("OriginalDevEnvironment");
		
		Element elemTemp2 = doc.createElement("DevOS");
		elemTemp2.setTextContent((String)hmMap.get(DEV_OS));
        elemTemp.appendChild(elemTemp2);
        
		Element elemTemp4 = doc.createElement("DevTool");
		elemTemp4.setTextContent((String)hmMap.get(DEV_TOOL));
        elemTemp.appendChild(elemTemp4);
        
        Element elemTemp10 = doc.createElement("DevLanguage");
		elemTemp10.setTextContent("string");
        elemTemp.appendChild(elemTemp10);
        
		modelPart.appendChild(elemTemp);
		
	} catch(Exception e) {
		e.printStackTrace();
	}
	
}



public void appendDate(Document doc, Map hmMap, Element modelPart)  throws Exception {
	try {
		Element elemTemp = doc.createElement("Date");
		
		Element elemTemp2 = doc.createElement("CreatedOn");
		elemTemp2.setTextContent((String)hmMap.get(ORIGINATED));
        elemTemp.appendChild(elemTemp2);
		
		Element elemTemp3 = doc.createElement("CreationDateFormat");
		elemTemp3.setTextContent("MDY");
        elemTemp.appendChild(elemTemp3);
		
		Element elemTemp4 = doc.createElement("VersionReleaseDate");
		elemTemp4.setTextContent((String)hmMap.get(STATE_RELEASED_ACTUAL_STR));
        elemTemp.appendChild(elemTemp4);
		
		Element elemTemp5 = doc.createElement("ReleaseDateFormat");
		elemTemp5.setTextContent("MDY");
        elemTemp.appendChild(elemTemp5);
		
		Element elemTemp6 = doc.createElement("LastModifiedOn");
		elemTemp6.setTextContent((String)hmMap.get(CURRENT_DOT_ACTUAL));
        elemTemp.appendChild(elemTemp6);
		
		Element elemTemp7 = doc.createElement("ModificationDateFormat");
		elemTemp7.setTextContent("MDY");
        elemTemp.appendChild(elemTemp7);
		
		modelPart.appendChild(elemTemp);
		
	} catch(Exception e) {
		e.printStackTrace();
	}
	
}



public void appendVersion(Document doc, Map hmMap, Element modelPart) throws Exception {
	try {
		Element elemTemp = doc.createElement("Version");
		
		Element elemTemp2 = doc.createElement("VersionID");
		elemTemp2.setTextContent((String)hmMap.get(REVISION));
        elemTemp.appendChild(elemTemp2);
        
		modelPart.appendChild(elemTemp);
	} catch(Exception e) {
		e.printStackTrace();
	}
	
}



public void appendRAA(Context context, Document doc, Map hmMap, Element modelPart) throws Exception {
	try {
		Element elemTemp = doc.createElement("RAA");
       
		Element elemTemp2 = doc.createElement("CreatedBy");
		elemTemp2.setTextContent((String)PersonUtil.getFullName(context, (String)hmMap.get(OWNER)));
        elemTemp.appendChild(elemTemp2);
		
		Element elemTemp3 = doc.createElement("ModifiedBy");
		elemTemp3.setTextContent((String)PersonUtil.getFullName(context, (String)hmMap.get(OWNER)));
        elemTemp.appendChild(elemTemp3);
        
		Element elemTemp7 = doc.createElement("Organization");
		elemTemp7.setTextContent((String)hmMap.get(ORGANIZATION));
        elemTemp.appendChild(elemTemp7);
        
        Element elemTemp8 = doc.createElement("DeveloperCompanyID");
		elemTemp8.setTextContent((String)hmMap.get(OWNER));
        elemTemp.appendChild(elemTemp8);
        
		Element elemTemp9 = doc.createElement("MaturityState");
		elemTemp9.setTextContent((String)hmMap.get(CURRENT));
        elemTemp.appendChild(elemTemp9);
        
        Element elemTemp10 = doc.createElement("Approver");
        elemTemp10.setTextContent("Not Available");
        elemTemp.appendChild(elemTemp10);
        
        Element elemTemp15 = doc.createElement("ApprovedOn");
        elemTemp15.setTextContent((String)hmMap.get(STATE_FROZEN_ACTUAL_STR));
        elemTemp.appendChild(elemTemp15);
        
        Element elemTemp16 = doc.createElement("ApprovedDateFormat");
        elemTemp16.setTextContent("MDY");
        elemTemp.appendChild(elemTemp16);
        
		modelPart.appendChild(elemTemp);
		
	} catch(Exception e) {
		e.printStackTrace();
	}
	
}



public void appendSpecial(Document doc, Map hmMap, Element modelPart) throws Exception {
	try {
		Element elemTemp = doc.createElement("Special");
		
        Element elemTemp3 = doc.createElement("ContractNumber");
        elemTemp3.setTextContent("Not Available");
        elemTemp.appendChild(elemTemp3);
        
		modelPart.appendChild(elemTemp);
	} catch(Exception e) {
		e.printStackTrace();
	}
	
}



public void appendObjectID(Document doc, Map hmMap, Element modelPart) throws Exception {
	try {
		Element elemTemp = doc.createElement("ObjectID");
        
		Element elemTemp2 = doc.createElement(UNIQUE_ID);
		elemTemp2.setTextContent((String)hmMap.get(KEY_PHYSICALID));
        elemTemp.appendChild(elemTemp2);
        
        Element elemTemp7 = doc.createElement("Name");
        elemTemp7.setTextContent((String)hmMap.get(NAME));
        elemTemp.appendChild(elemTemp7);
       
		Element elemTemp11 = doc.createElement("Format");
		elemTemp11.setTextContent((String)hmMap.get(SELECT_TDP_EXPORT_FORMATS));
        elemTemp.appendChild(elemTemp11);
        
		modelPart.appendChild(elemTemp);
	} catch(Exception e) {
		e.printStackTrace();
	}
	
}



public void appendIP(Document doc, Map hmMap, Element modelPart) throws Exception {
	try {
		Element elemTemp = doc.createElement("IP");
		
		
		Element elemTemp2 = doc.createElement(STR_COPYRIGHT);
		elemTemp2.setTextContent((String)hmMap.get(COPYRIGHT));
        elemTemp.appendChild(elemTemp2);
        
        
        Element elemTemp3 = doc.createElement("License");
        elemTemp3.setTextContent((String)hmMap.get(LICENSE));
        elemTemp.appendChild(elemTemp3);
        
        modelPart.appendChild(elemTemp);
        
	} catch(Exception e) {
		e.printStackTrace();
	}
}



public void appendExportControl(Document doc, Map hmMap, Element modelPart) throws Exception {
	try {
		Element elemTemp = doc.createElement("GTC_GDA");
        Element elemTemp1 = doc.createElement("ClassificationNo");
        elemTemp1.setTextContent((String)hmMap.get(EXPORT_CONTROL));
        elemTemp.appendChild(elemTemp1);
        modelPart.appendChild(elemTemp);
		
	} catch(Exception e) {
		e.printStackTrace();
	}
	
}

public void checkoutPartsDerivedOutFiles(Context context, DomainObject object, String strFilePath, StringList slPartsName, String strDerivedOutputId) throws Exception {
	System.out.println("checkoutPartsDerivedOutFiles {} Starts");
	StringList slBus = new StringList();
	slBus.add("format.file.name");
	slBus.add("format.file.format");
	String strFile = null;
    String strFormat = null;
    try
    {
    	
		Map hmMap = object.getInfo(context, slBus);
		StringList slFile = new StringList();
		StringList slFormat = new StringList();
		int slSize = 0;
		if(hmMap!=null && !hmMap.isEmpty()) {
			if(hmMap.get("format.file.name") instanceof StringList) {
				slFile = (StringList) hmMap.get("format.file.name");
			} else if(hmMap.get("format.file.name") instanceof String) {
				slFile.add((String)hmMap.get("format.file.name"));
			} 
			
			if(hmMap.get("format.file.format") instanceof StringList) {
				slFormat = (StringList) hmMap.get("format.file.format");
			} else if(hmMap.get("format.file.format") instanceof String) {
				slFormat.add((String)hmMap.get("format.file.format"));
			}
		}
		
		
		if(slFile!=null && !slFile.isEmpty() && slFormat!=null && !slFormat.isEmpty()) {
			slSize = slFile.size();
			for(int i=0;i<slSize;i++) {
				strFile = (String)slFile.getElement(i);
				strFormat = (String)slFormat.getElement(i);
				if(strFile!=null) {
					object.checkoutFile(context, false, strFormat,strFile, strFilePath);
					
					slPartsName.add(strFile+PIPE+strDerivedOutputId+PIPE+strFormat);
				}
			}
		}
		
    } catch (Exception e) {
    	System.out.println("Exception error in menthod : checkoutPartsDerivedOutFiles {}");
    	e.printStackTrace();
    }
	
}

public JsonObject generateCADModelManifestFileAndCheckinToDerivedOutput(Context context, DomainObject domObj,Map hmMap, MapList mlChildItem, String strFilePath, String strPartName) throws Exception {
	JsonObjectBuilder output = Json.createObjectBuilder();
	DomainObject domDerivedObj = null;
	StringBuilder sb = new StringBuilder();
	String strName = null;
	String sFileNameTemp = null;
	String consumingApp = null;
	String ModelManifestType = null;
	consumingApp = (String)hmMap.get(SELECT_BOE_TDP_CONSUMING_APPLICATION);
	ModelManifestType = (String)hmMap.get(SELECT_BOE_TDP_MODEL_MANIFEST_TYPE);
	MapList mlChildTempItem = new MapList();
	int mlSize = mlChildItem.size();
	if(mlSize>0) {
		Map hmTempMap = null;
		for(int i=0;i<mlSize;i++) {
			hmTempMap = (Map)mlChildItem.get(i);
			if(strPartName!=null && strPartName.equals((String)hmTempMap.get(NAME))) {
				mlChildTempItem.add(hmTempMap);
			}
		}
	}
	
	
	boolean isAllowed = true;
	
	try {
		StringList slPartsName = null;
		Map<String,Element> hmAllElem = null;
		//Creating a DocumentBuilder Object
         DocumentBuilderFactory dbFactory = null;
         DocumentBuilder dBuilder = null;
         //Create a new Document
         Document doc = null;
         Element rootElement = null;
         //Creating the root element
         
         // getting the system date
         Date date = new Date();
           
         // getting the object of the Timestamp class
         Timestamp ts = new Timestamp(date.getTime());
         
         SimpleDateFormat formatter  = new SimpleDateFormat("yyyy-MM-dd'T'HHmmss'Z'");
         
		 sFileNameTemp = BOEING_81205_PREFIX+(String)hmMap.get(SELECT_ATTRIBUTE_TITLE)+STR_UNDERSCORE+formatter.format(ts);
         
         if(mlChildTempItem!=null) {
        	 slPartsName = new StringList();
     		 hmAllElem = new HashMap<String,Element>();
     		 //Creating a DocumentBuilder Object
             dbFactory = DocumentBuilderFactory.newInstance();
             dBuilder = dbFactory.newDocumentBuilder();
             //Create a new Document
             doc = dBuilder.newDocument();
             rootElement = null;
        	 
        	 rootElement = doc.createElement("CADManifest");
        	 rootElement.setAttribute("xmlns", "http://www.mossec.org/manifests/1.0");
        	 rootElement.setAttribute("xmlns:xsi", "http://www.w3.org/2001/XMLSchema-instance");
        	 rootElement.setAttribute("xsi:schemaLocation", "http://www.mossec.org/manifests/1.0 schema.xsds");
        	 
        	 doc.appendChild(rootElement);
         }
         
         
    	File file = null;
    	
    	if(((String)hmMap.get(NAME)).contains(CONSTANT_PKG) && mlChildTempItem!=null && ModelManifestType.contains("CADModel")) {
    		addSubElementToNodeManifest(context, doc,rootElement,"GeneralPLMInfo",hmMap,mlChildTempItem,slPartsName,strFilePath);
    	}
    	
        
        String sFileName = null;
        if(((String)hmMap.get(NAME)).contains(CONSTANT_PKG) && mlChildTempItem!=null && ModelManifestType.contains("CADModel")) {
        	
        	//writing the content into XML file
            DOMSource source = new DOMSource(doc);
            
            String xmlString = convertDomSourceToString(source);
            
			sFileName = strFilePath+"/CADManifest_"+strPartName+XML_EXTENSION;
	        
	        FileWriter fileWriter = null;
	        
	        try  {
	        	
	        	fileWriter = new FileWriter(sFileName, StandardCharsets.UTF_8);
	        	fileWriter.write(xmlString);
	         	fileWriter.flush();
		        
	        } catch (IOException e) {
	        	System.err.println("An error occurred while writing to the xml file: " + e.getMessage());
	        } finally {
	            // Ensures the FileWriter is closed, even if an exception occurs.
	            if (fileWriter != null) {
	                try {
	                    fileWriter.close();
	                } catch (IOException e) {
	                    System.err.println("Error closing the file: " + e.getMessage());
	                }
	            }
	        }
        
	        if(mlChildItem!=null)
	        	sb = writeHTMLContent(context,domObj,hmMap,mlChildItem,strFilePath,null,null);
	        else {
	        	
	        	sb = writeHTMLContent(context,domObj,hmMap,null,strFilePath,strName,null);
	        }
        	
			if(mlChildItem!=null)
				file = new File(strFilePath+"/CADManifest.html");
		
			try (BufferedWriter writer = new BufferedWriter(new FileWriter(file))) {
			    writer.append(sb);
			}
		}
		
        preparePackageCADDerivedoutZipFile(context, domObj, domDerivedObj, hmMap, strFilePath, sFileNameTemp, isAllowed);
        
		
         if(mlChildItem!=null)
        	 output.add(KEY_SUCCESS,"Sucessfully generated Model Manifest file for Package - "+(String)hmMap.get(NAME)+" as derived output.");
         else
        	 output.add(KEY_SUCCESS,"Sucessfully generated Package Manifest file for Package - "+(String)hmMap.get(NAME)+" as derived output.");
	} catch(Exception e) {
		if(mlChildItem!=null)
			output.add(KEY_ERROR,"Failed to generat Model Manifest file for Package - "+(String)hmMap.get(NAME)+" as derived output.");
		else
			output.add(KEY_ERROR,"Failed to generat Package Manifest file for Package - "+(String)hmMap.get(NAME)+" as derived output.");
		e.printStackTrace();
	}
	return output.build();
}

private void preparePackageCADDerivedoutZipFile(Context context,DomainObject domObj, DomainObject domDerivedObj, Map hmMap,String strFilePath,String sFileNameTemp,boolean isAllowed) throws Exception {
	
	StringList objectSelects = new StringList();
	objectSelects.add(KEY_PHYSICALID);
    objectSelects.add(NAME);
    objectSelects.add(REVISION);
    objectSelects.add(OWNER);
    objectSelects.add(ORIGINATED);
	objectSelects.add("format.file.name");
    objectSelects.add("format.file.format");
	
    
    StringList relSelects = new StringList();
    relSelects.add(DomainConstants.SELECT_RELATIONSHIP_ID);
    relSelects.add(DomainConstants.SELECT_LEVEL);
    
    String strUser = context.getUser();
	 ContextUtil.pushContext(context, USER_AGENT,DomainConstants.EMPTY_STRING, DomainConstants.EMPTY_STRING);
     MapList mlDocItem = domObj.getRelatedObjects(context, // context
				REL_BOE_DERIVEDOUTPUT_RELATIONSHIP, // relPatern
				TYPE_DERIVEDOUTPUT_ENTITY, // typePattern
				objectSelects, // busSelects
				relSelects, // relSelects
				false, //
				true, //
				(short) 1, //
				EMPTY,
				EMPTY, 
				0);
     
     String sId = null;
     String sFName = null;
     String sFFormat = null;
     if(mlDocItem!=null && !mlDocItem.isEmpty()) {
    	 Map hmDoc = (Map)mlDocItem.get(0);
    	 sId = (String)hmDoc.get(KEY_PHYSICALID);
    	 domDerivedObj = DomainObject.newInstance(context, sId);
    	 if(((String)hmMap.get(NAME)).contains(CONSTANT_PKG)) {
			 sFName = (String)hmDoc.get("format.file.name");
           	 sFFormat = (String)hmDoc.get("format.file.format");
        	 if(UIUtil.isNotNullAndNotEmpty(sFName) && UIUtil.isNotNullAndNotEmpty(sFFormat)) {
           		 domDerivedObj.checkoutFile(context, false, sFFormat, sFName, strFilePath);
	           	 unzipFile(sFName,strFilePath);
	           	 File fzip = new File(strFilePath+File.separator+sFName);
	           	 if(fzip!=null && fzip.exists())
	           	 {
	           		fzip.delete();
	           	 }
           	 }
    	 }
		 
    	 String sFileZipName = prepaireZipFile(context,strFilePath, hmMap,sFileNameTemp,isAllowed);
    	 //zipFilePath+PIPE+sFileName
    	 StringList slZipPath = FrameworkUtil.split(sFileZipName, PIPE);
    	 
    	 domDerivedObj.checkinFile(context, true, false, EMPTY, "Output", slZipPath.get(1), slZipPath.get(0));
    	 
    	 
    	 deleteFileAndFolder(slZipPath.get(0));
    	 
     } else {
    	 
    	 sId = createObject(context,TYPE_DERIVEDOUTPUT_ENTITY,(String)hmMap.get(NAME)+STR_UNDERSCORE+(String)hmMap.get(REVISION),REV_DERIVEDOUTPUT,VPLM_PRIVATE,domObj);
    	 
    	 domDerivedObj = DomainObject.newInstance(context, sId);
    	 String sFileZipName = prepaireZipFile(context,strFilePath, hmMap, sFileNameTemp,isAllowed);
    	 //zipFilePath+PIPE+sFileName
    	 StringList slZipPath = FrameworkUtil.split(sFileZipName, PIPE);
    	 domDerivedObj.checkinFile(context, true, false, EMPTY, "Output", slZipPath.get(1), slZipPath.get(0));
    	 domDerivedObj.setOwner(context, strUser);
    	 
    	 deleteFileAndFolder(slZipPath.get(0));
     }
     ContextUtil.popContext(context);
	
}

public JsonObject generateModelManifestFileAndCheckinToDerivedOutput(Context context, DomainObject domObj,Map hmMap, MapList mlChildItem, String strFilePath) throws Exception {
	JsonObjectBuilder output = Json.createObjectBuilder();
	DomainObject domDerivedObj = null;
	StringBuilder sb = new StringBuilder();
	String strName = null;
	String sFileNameTemp = null;
	String consumingApp = null;
	String ModelManifestType = null;
	consumingApp = (String)hmMap.get(TO_TDP_PACKAGE_PUBLICATION_FROM_ATTRIBUTE_BOE_TDP_CONSUMING_APPLICATION);
	ModelManifestType = (String)hmMap.get(TO_TDP_PACKAGE_PUBLICATION_FROM_ATTRIBUTE_BOE_TDP_MODEL_MANIFEST_TYPE);
	
	StringList slManifestTypes = FrameworkUtil.split(ModelManifestType, PIPE);
	
	boolean isAllowed = true;
	if(UIUtil.isNotNullAndNotEmpty(ModelManifestType) && !ModelManifestType.contains("CADModel"))
		isAllowed = false;
	else if(UIUtil.isNotNullAndNotEmpty(ModelManifestType) && ModelManifestType.contains("CADModel"))
		isAllowed = true;
	
	try {
		StringList slPartsName = null;
		Map<String,Element> hmAllElem = null;
		//Creating a DocumentBuilder Object
         DocumentBuilderFactory dbFactory = null;
         DocumentBuilder dBuilder = null;
         //Create a new Document
         Document doc = null;
         Element rootElement = null;
         //Creating the root element
         
         // getting the system date
         Date date = new Date();
           
         // getting the object of the Timestamp class
         Timestamp ts = new Timestamp(date.getTime());
         
         SimpleDateFormat formatter  = new SimpleDateFormat("yyyy-MM-dd'T'HHmmss'Z'");
         
         sFileNameTemp = BOEING_81205_PREFIX+(String)hmMap.get(SELECT_ATTRIBUTE_TITLE)+STR_UNDERSCORE+formatter.format(ts);
         
		 if(mlChildItem==null) {
			ContextUtil.pushContext(context, USER_AGENT,DomainConstants.EMPTY_STRING, DomainConstants.EMPTY_STRING);
			checkoutPackageDerivedOutFiles(context,domObj,strFilePath,null);
			ContextUtil.popContext(context);
		 }
		 
		 sb = writeHTMLContent(context,domObj,hmMap,null,strFilePath,strName,null);
				
		 File file = new File(strFilePath+"/DigitalDataPackage.html");
	
		 try (BufferedWriter writer = new BufferedWriter(new FileWriter(file))) {
			writer.append(sb);
		 }
         
		 int slZise = slManifestTypes.size();
		 String sModelName = null;
		 slDocFiles = new StringList();
		 for(int iModel = 0; iModel<slZise; iModel++){
			 sModelName = (String)slManifestTypes.elementAt(iModel);
			 slPartsName = new StringList();
			 hmAllElem = new HashMap<String,Element>();
			 //Creating a DocumentBuilder Object
			 dbFactory = DocumentBuilderFactory.newInstance();
			 dBuilder = dbFactory.newDocumentBuilder();
			 //Create a new Document
			 doc = dBuilder.newDocument();
			 rootElement = null;
			 
			 if(UIUtil.isNotNullAndNotEmpty(sModelName) && sModelName.contains("CADModel")) {
				 rootElement = doc.createElement("DigitalDataPackage");
				 rootElement.setAttribute("xmlns:xsi", "http://www.w3.org/2001/XMLSchema-instance");
				 rootElement.setAttribute("xmlns:xsd", "http://www.w3.org/2001/XMLSchema#");
				 rootElement.setAttribute("xmlns:dc", "http://purl.org/dc/elements/1.1/");
				 rootElement.setAttribute("xmlns:dcterms", "http://purl.org/dc/terms/");
				 rootElement.setAttribute("xmlns:dic", "http://www.prostep.org/ontologies/ddp/dictionary/4.0");
				 rootElement.setAttribute("xsi:noNamespaceSchemaLocation", "DigitalDataPackage.xsd");
				 rootElement.setAttribute("xmlns:tdp", "http://www.mossec.org/manifests/1.0");
				 rootElement.setAttribute("Version", "4.0");
				 
				 doc.appendChild(rootElement);
			 }
			
			if(((String)hmMap.get(NAME)).contains(CONSTANT_PUB) && mlChildItem==null && sModelName.contains("CADModel")) {
				strName = (String)hmMap.get(TO_TDP_PACKAGE_PUBLICATION_FROM_NAME);
				hmMap.remove(TO_TDP_PACKAGE_PUBLICATION_FROM_NAME);
				addSubElementToNodeDDPManifest(context, doc,rootElement,HEADER,hmMap,mlChildItem,slPartsName,strFilePath,strName,sFileNameTemp);
			} 
			else if(((String)hmMap.get(NAME)).contains(CONSTANT_PUB) && (sModelName.contains("RequirementModel") || sModelName.contains("ArchitectureModel") || sModelName.contains("BehavioralModel"))){
				addSubElementToNodeMDZipDDPManifest(context, hmMap,slPartsName,strFilePath,strName,sFileNameTemp,sModelName, slManifestTypes,slDocFiles);
			}
			
			String sFileName = null;
			if(((String)hmMap.get(NAME)).contains(CONSTANT_PUB) && UIUtil.isNotNullAndNotEmpty(sModelName) && sModelName.contains("CADModel")) {
				
				//writing the content into XML file
				DOMSource source = new DOMSource(doc);
				
				String xmlString = convertDomSourceToString(source);
				
				sFileName = strFilePath+"/DigitalDataPackage_CADModel.xml";
				
				FileWriter fileWriter = null;
				
				try  {
					
					fileWriter = new FileWriter(sFileName, StandardCharsets.UTF_8);
					fileWriter.write(xmlString);
					fileWriter.flush();
					
				} catch (IOException e) {
					System.err.println("An error occurred while writing to the xml file: " + e.getMessage());
				} finally {
					// Ensures the FileWriter is closed, even if an exception occurs.
					if (fileWriter != null) {
						try {
							fileWriter.close();
						} catch (IOException e) {
							System.err.println("Error closing the file: " + e.getMessage());
						}
					}
				}
			}
			
		}
		
		preparePublicationDerivedOutZipFile(context, domObj, domDerivedObj, strFilePath, hmMap, sFileNameTemp, isAllowed, sb, file);
		 
		
         if(mlChildItem!=null)
        	 output.add(KEY_SUCCESS,"Sucessfully generated Model Manifest file for Package - "+(String)hmMap.get(NAME)+" as derived output.");
         else if(isXMLValidated && mlChildItem==null)
        	 output.add(KEY_SUCCESS,"Sucessfully generated Package Manifest file for Package - "+(String)hmMap.get(NAME)+" as derived output.\n Validated the generated Package Manifest XML with XSD.\n" + xsdValidationReport);
         else if(!isXMLValidated && mlChildItem==null)
        	 output.add(KEY_ERROR,"Sucessfully generated Package Manifest file for Package - "+(String)hmMap.get(NAME)+" as derived output.\n Failed to valiadte the generated Package Manifest XML with XSD.\n" + xsdValidationReport);
	} catch(Exception e) {
		if(mlChildItem!=null)
			output.add(KEY_ERROR,"Failed to generat Model Manifest file for Package - "+(String)hmMap.get(NAME)+" as derived output.");
		else
			output.add(KEY_ERROR,"Failed to generat Package Manifest file for Package - "+(String)hmMap.get(NAME)+" as derived output.");
		e.printStackTrace();
	}
	return output.build();
}


private void preparePublicationDerivedOutZipFile(Context context,DomainObject domObj,DomainObject domDerivedObj,String strFilePath,Map hmMap,String sFileNameTemp,boolean isAllowed,StringBuilder sb,File file) throws Exception {
	
	StringList objectSelects = new StringList();
	objectSelects.add(KEY_PHYSICALID);
    objectSelects.add(NAME);
    objectSelects.add(REVISION);
    objectSelects.add(OWNER);
    objectSelects.add(ORIGINATED);
	objectSelects.add("format.file.name");
    objectSelects.add("format.file.format");
	
    
    StringList relSelects = new StringList();
    relSelects.add(DomainConstants.SELECT_RELATIONSHIP_ID);
    relSelects.add(DomainConstants.SELECT_LEVEL);
    
    String strUser = context.getUser();
	 ContextUtil.pushContext(context, USER_AGENT,DomainConstants.EMPTY_STRING, DomainConstants.EMPTY_STRING);
     MapList mlDocItem = domObj.getRelatedObjects(context, // context
				REL_BOE_DERIVEDOUTPUT_RELATIONSHIP, // relPatern
				TYPE_DERIVEDOUTPUT_ENTITY, // typePattern
				objectSelects, // busSelects
				relSelects, // relSelects
				false, //
				true, //
				(short) 1, //
				EMPTY,
				EMPTY, 
				0);
     
     String sId = null;
     String sFName = null;
     String sFFormat = null;
     String sFileName = null;
     if(mlDocItem!=null && !mlDocItem.isEmpty()) {
    	 Map hmDoc = (Map)mlDocItem.get(0);
    	 sId = (String)hmDoc.get(KEY_PHYSICALID);
    	 domDerivedObj = DomainObject.newInstance(context, sId);
    	 if(((String)hmMap.get(NAME)).contains(CONSTANT_PKG)) {
			 sFName = (String)hmDoc.get("format.file.name");
           	 sFFormat = (String)hmDoc.get("format.file.format");
        	 if(UIUtil.isNotNullAndNotEmpty(sFName) && UIUtil.isNotNullAndNotEmpty(sFFormat)) {
           		 domDerivedObj.checkoutFile(context, false, sFFormat, sFName, strFilePath);
	           	 unzipFile(sFName,strFilePath);
	           	 File fzip = new File(strFilePath+File.separator+sFName);
	           	 if(fzip!=null && fzip.exists())
	           	 {
	           		fzip.delete();
	           	 }
           	 }
    	 }
		 
    	 String sFileZipName = prepaireZipFile(context,strFilePath, hmMap,sFileNameTemp,isAllowed);
    	 //zipFilePath+PIPE+sFileName
    	 StringList slZipPath = FrameworkUtil.split(sFileZipName, PIPE);
    	 
    	 domDerivedObj.checkinFile(context, true, false, EMPTY, "Output", slZipPath.get(1), slZipPath.get(0));
    	 
    	 
    	 if(((String)hmMap.get(NAME)).contains(CONSTANT_PUB)) {
    		 sId = (String)hmMap.get(KEY_PHYSICALID);
    		 domDerivedObj = DomainObject.newInstance(context, sId);
    		 domDerivedObj.checkinFile(context, true, false, EMPTY, "TDP_Publication", slZipPath.get(1), slZipPath.get(0));
    		 
    		 sFileName = strFilePath+FORWARD_SLASH+(String)hmMap.get(NAME)+EXT_JSON;
    		 
    		 sb = new StringBuilder();
    		 sb.append("{'logs':'Its a json file'}");
    		 file = new File(sFileName);
    		 try (BufferedWriter writer = new BufferedWriter(new FileWriter(file))) {
    		 	writer.append(sb);
    		 }
    		 
	        domDerivedObj.checkinFile(context, true, false, EMPTY, "TDP_Report", (String)hmMap.get(NAME)+EXT_JSON,strFilePath); 
    		 
    		 
    		 
    	 }
    	 
    	 
    	 deleteFileAndFolder(slZipPath.get(0));
    	 
     } else {
    	 
    	 sId = createObject(context,TYPE_DERIVEDOUTPUT_ENTITY,(String)hmMap.get(NAME)+STR_UNDERSCORE+(String)hmMap.get(REVISION),REV_DERIVEDOUTPUT,VPLM_PRIVATE,domObj);
    	 
    	 domDerivedObj = DomainObject.newInstance(context, sId);
    	 String sFileZipName = prepaireZipFile(context,strFilePath, hmMap, sFileNameTemp,isAllowed);
    	 //zipFilePath+PIPE+sFileName
    	 StringList slZipPath = FrameworkUtil.split(sFileZipName, PIPE);
    	 domDerivedObj.checkinFile(context, true, false, EMPTY, "Output", slZipPath.get(1), slZipPath.get(0));
    	 domDerivedObj.setOwner(context, strUser);
    	 
    	 if(((String)hmMap.get(NAME)).contains(CONSTANT_PUB)) {
    		 sId = (String)hmMap.get(KEY_PHYSICALID);
    		 domDerivedObj = DomainObject.newInstance(context, sId);
    		 domDerivedObj.checkinFile(context, true, false, EMPTY, "TDP_Publication", slZipPath.get(1), slZipPath.get(0));
    		 
    		 sFileName = strFilePath+FORWARD_SLASH+(String)hmMap.get(NAME)+EXT_JSON;
    		 
    		 sb = new StringBuilder();
    		 sb.append("{'logs':'Its a json file'}");
    		 file = new File(sFileName);
    		 try (BufferedWriter writer = new BufferedWriter(new FileWriter(file))) {
    		 	writer.append(sb);
    		 }
    		 
    		 domDerivedObj.checkinFile(context, true, false, EMPTY, "TDP_Report", (String)hmMap.get(NAME)+EXT_JSON,strFilePath); 
    		 
    	 }
    	 
    	 deleteFileAndFolder(slZipPath.get(0));
     }
     ContextUtil.popContext(context);
}

public void addSubElementToNodeMDZipDDPManifest(Context context, Map hmMap, StringList slPartsName, String strFilePath,String strName, String sFileNameTemp, String ModelManifestType, StringList slManifestTypes,StringList slDocFiles) throws Exception {
	try {
        String consumingApp = (String)hmMap.get(TO_TDP_PACKAGE_PUBLICATION_FROM_ATTRIBUTE_BOE_TDP_CONSUMING_APPLICATION);
        String receivingOrg = (String)hmMap.get(TO_TDP_PACKAGE_PUBLICATION_FROM_ATTRIBUTE_BOE_TDP_RECEIVING_ORGANIZATION_NAME);
        StringList objectSelects = new StringList();
        objectSelects.addAll(getPartsBusSelect());
    	objectSelects.add(DomainConstants.SELECT_DESCRIPTION);
    	
    	ContextUtil.pushContext(context, USER_AGENT,DomainConstants.EMPTY_STRING, DomainConstants.EMPTY_STRING);
        DomainObject domObj = DomainObject.newInstance(context, (String)hmMap.get(KEY_PHYSICALID));
        DomainObject domPackage = DomainObject.newInstance(context, (String)hmMap.get(KEY_PHYSICALID));
        MapList mlDocItem = domObj.getRelatedObjects(context, // context
   				"TDP_PackagePublication", // relPatern
   				"TDP_CollaborationPackage", // typePattern
   				objectSelects, // busSelects
   				null, // relSelects
   				true, //
   				false, //
   				(short) 1, //
   				EMPTY,
   				EMPTY, 
   				0);
        
        
        
        int mlLen = mlDocItem.size();
		int mlChildLen = 0;
		Map hmTempMap = null;
		MapList mlChildItem = null;
		
		if(mlLen>0) {
			for(int i=0;i<mlLen;i++) {
				hmTempMap = (Map)mlDocItem.get(i);
				domObj = DomainObject.newInstance(context, (String)hmTempMap.get(KEY_PHYSICALID));
				mlChildItem = domObj.getRelatedObjects(context, // context
						REL_PACKAGE_CONTENT, // relPatern
						"Document", // typePattern
						objectSelects, // busSelects
						null, // relSelectss
						false, //
						true, //
						(short) 1, //
						EMPTY,
						EMPTY, 
						0);
				
				
				mlChildLen = mlChildItem.size();
				if(mlChildLen>0) {
					for(int ii=0;ii<mlChildLen;ii++) {
						hmTempMap = (Map)mlChildItem.get(ii);
						domObj = DomainObject.newInstance(context, (String)hmTempMap.get(KEY_PHYSICALID));
						checkoutMDzipFiles(context, domObj, strFilePath,slDocFiles);
					}
					prepareMDZipManifest(context,domPackage, strFilePath, ModelManifestType,consumingApp,receivingOrg, hmMap, slManifestTypes, slDocFiles);
				}
			}
				    
		}
        
        ContextUtil.popContext(context);
        
	}catch(Exception e) {
		e.printStackTrace();
	}
	
}

private static void deleteExtractedSubfolders(File dir) {
    File[] files = dir.listFiles();
    
    if (files != null) {
        for (File file : files) {
            if (file.isDirectory()) {
                // Check if the subfolder name contains "_extracted"
                if (file.getName().contains("_extracted")) {
                    boolean deleted = deleteDirectory(file);
                    if (deleted) {
                        System.out.println("Deleted: " + file.getAbsolutePath());
                    } else {
                        System.out.println("Failed to delete: " + file.getAbsolutePath());
                    }
                }
            }
        }
    }
}

// Helper method to recursively delete a directory and its contents
private static boolean deleteDirectory(File dir) {
    File[] contents = dir.listFiles();
    if (contents != null) {
        for (File file : contents) {
            deleteDirectory(file); // Recursive call
        }
    }
    return dir.delete();
}

public void prepareMDZipManifest(Context context, DomainObject object, String strFilePath, String ModelManifestType,String consumingApp, String receivingOrg, Map hmMapPUB,StringList slManifestTypes,StringList slDocFiles) throws Exception {
	String strDescription = (String)object.getInfo(context, DomainConstants.SELECT_DESCRIPTION);
	Map hmMap = convertDocumentDescriptionValueToMap(strDescription, object);
	receivingOrg = receivingOrg.replaceAll("-DE", "");
	String sFileName = (String)hmMap.get(FILE_NAME);
	hmMap.put(KEY_MSOSA_MODEL_TYPE,ModelManifestType);
	hmMap.put(FILE_PATH, strFilePath);
	hmMap.put("stdItemFile", strFilePath+File.separator+sFileName);
	hmMap.put(RECEIVING_ORG, receivingOrg);
	
	strConsumingApp = consumingApp;
	if(UIUtil.isNotNullAndNotEmpty(strConsumingApp) && strConsumingApp.contains("-"))
		   strConsumingApp = strConsumingApp.replaceAll("-", " ");
	
	prepaireMDZipBasedManifest(context , hmMap, object, hmMapPUB, slManifestTypes, slDocFiles);
}

public void checkoutMDzipFiles(Context context, DomainObject object, String strFilePath, StringList slDocFiles) throws Exception {
	System.out.println("checkoutMDzipFiles {} Starts");
	StringList slBus = new StringList();
	slBus.add("format.file.name");
	slBus.add("format.file.format");
	String strFile = null;
	String strFormat = null;
	try
	{
		
		Map hmMap = object.getInfo(context, slBus);
		StringList slFile = new StringList();
		StringList slFormat = new StringList();
		int slSize = 0;
		if(hmMap!=null && !hmMap.isEmpty()) {
			if(hmMap.get("format.file.name") instanceof StringList) {
				slFile = (StringList) hmMap.get("format.file.name");
			} else if(hmMap.get("format.file.name") instanceof String) {
				slFile.add((String)hmMap.get("format.file.name"));
			} 
			
			if(hmMap.get("format.file.format") instanceof StringList) {
				slFormat = (StringList) hmMap.get("format.file.format");
			} else if(hmMap.get("format.file.format") instanceof String) {
				slFormat.add((String)hmMap.get("format.file.format"));
			}
		}
		
		
		if(slFile!=null && !slFile.isEmpty() && slFormat!=null && !slFormat.isEmpty()) {
			slSize = slFile.size();
			for(int i=0;i<slSize;i++) {
				strFile = (String)slFile.getElement(i);
				strFormat = (String)slFormat.getElement(i);
				if(strFile!=null && !strFile.contains(XML_EXTENSION)) {
					
					object.checkoutFile(context, false, strFormat,strFile, strFilePath);
					if(!slDocFiles.contains(strFile))
						slDocFiles.add(strFile);
					
				}
			}
		}
		
	} catch (Exception e) {
		System.out.println("Exception error in menthod : checkoutMDzipFiles {}");
		e.printStackTrace();
	}
	
}

public void addSubElementToNodeDDPManifest(Context context, Document doc, Element rootElement, String nodeName,
		Map hmMap, MapList mlChildItem, StringList slPartsName, String strFilePath,String strName, String sFileNameTemp) throws Exception {
	try {
        //Appending sub element to the root element
        Element modelPart = doc.createElement(nodeName);
        rootElement.appendChild(modelPart);
        //GTC_GDA
        appendSecurityClassification(context,doc,hmMap,modelPart,sFileNameTemp);
        
        modelPart = doc.createElement("Comments");
        rootElement.appendChild(modelPart);
        
        modelPart = doc.createElement(VIEWS);
        rootElement.appendChild(modelPart);
        
        appendViewPerson(context,doc,hmMap,modelPart);
        
        appendView(context,doc,hmMap,modelPart);
        
        modelPart = doc.createElement(DICTIONARY);
        rootElement.appendChild(modelPart);
        appendDictionary(context,doc,hmMap,modelPart, strFilePath,strName);
        
	}catch(Exception e) {
		e.printStackTrace();
	}
	
}



private void appendViewPerson(Context context, Document doc, Map hmMap, Element modelPart) throws Exception {
	try {
		Element elemTemp = doc.createElement(VIEW);
		Element elemTemp1 = doc.createElement(DC_TITLE);
		elemTemp1.setTextContent(PERSON);
		elemTemp.appendChild(elemTemp1);
		Element elemTemp2 = doc.createElement(NODES);
		
		Element elemTemp3 = doc.createElement(NODE);
    	elemTemp3.setAttribute(KEY_REF, PERSON_DOT+PersonUtil.getFullName(context, (String)hmMap.get(OWNER)));
    	elemTemp2.appendChild(elemTemp3);
    	
    	Element elemTemp4 = doc.createElement(NODE);
    	elemTemp4.setAttribute(KEY_REF, PERSON_DOT+(String)hmMap.get(SELECT_BOE_TDP_RECEIVERS_FULL_NAME));
    	elemTemp2.appendChild(elemTemp4);
		
		elemTemp.appendChild(elemTemp2);
		
        modelPart.appendChild(elemTemp);
	}catch(Exception e) {
		e.printStackTrace();
	}
}



private void appendSources(Context context, Document doc, Map hmMap, Element modelPart, String strFilePath,
		String strName) throws Exception  {
	try {
		String strPartName = null;
		Element elemTemp = null;
		Element elemTempChildSources = null;
		String strFile = null;
		List<File> lFileList = getListOfFilesFromFolder(strFilePath);
		if ((lFileList != null)&& (lFileList.size() > 0)) {
    		for (File file : lFileList) {
    			strFile = file.getName();
				if(strFile!=null && strFile.contains(EXT_SMALL_3DXML) && strFile.contains("prd-") && file.exists() && !file.isDirectory()) {
					strPartName = strFile.replaceAll(EXT_SMALL_3DXML, "");
					elemTempChildSources = doc.createElement(CHILD_SOURCES);
					get3DXMLFileZipFiles(context,doc,strFile, strFilePath,elemTempChildSources,hmMap);
					
					elemTemp = doc.createElement(STR_SOURCE);
					Element elemTemp3dxml = doc.createElement(DC_IDENTIFIER);
					elemTemp3dxml.setTextContent(strFile);
					elemTemp.appendChild(elemTemp3dxml);
					Element elemTemp3dxmlTitle = doc.createElement(DC_TITLE);
					elemTemp3dxmlTitle.setTextContent(strFile);
					elemTemp.appendChild(elemTemp3dxmlTitle);
					
					Element elemTemp3dxmlExtent = doc.createElement(DCTERMS_EXTENT);
					elemTemp3dxmlExtent.setTextContent(""+Files.size(Paths.get(file.getAbsolutePath()))+"");
					elemTemp.appendChild(elemTemp3dxmlExtent);
					
					Element elemTemp3dxmlFormat = doc.createElement(DC_FORMAT);
					elemTemp3dxmlFormat.setTextContent(CAPITAL_ZIP);
					elemTemp.appendChild(elemTemp3dxmlFormat);
					
					// getting the system date
			         Date date = new Date();
			           
			         // getting the object of the Timestamp class
			         Timestamp ts = new Timestamp(date.getTime());
			         
			         SimpleDateFormat formatter  = new SimpleDateFormat("MM/dd/yyyy h:mm:ss a");
					
					Element elemTemp3dxmlCreated = doc.createElement(DCTERMS_CREATED);
					elemTemp3dxmlCreated.setTextContent(formatter.format(ts));
					elemTemp.appendChild(elemTemp3dxmlCreated);
					
					Element elemTemp3dxmlModified = doc.createElement(DCTERMS_MODIFIED);
					elemTemp3dxmlModified.setTextContent(formatter.format(ts));
					elemTemp.appendChild(elemTemp3dxmlModified);
					
					Element elemTempOwner = doc.createElement(STR_OWNER);
					elemTempOwner.setAttribute(KEY_REF, ORG_BOEING);
					elemTemp.appendChild(elemTempOwner);
					
					appendCADManifestUnderPackageManifest(lFileList,strFile,strPartName,elemTemp,doc,strFilePath);
					
					elemTemp.appendChild(elemTempChildSources);
					
					modelPart.appendChild(elemTemp);

				} else if(UIUtil.isNotNullAndNotEmpty(strFile) && (strFile.contains(EXT_STP) || strFile.contains(EXT_STPX) || strFile.contains(EXT_STEP) || strFile.contains(EXT_STEPX))){
					StringList slPartName = null;
					if(UIUtil.isNotNullAndNotEmpty(strFile) && (strFile.contains(EXT_STP) || strFile.contains(EXT_STPX) || strFile.contains(EXT_STEP) || strFile.contains(EXT_STEPX))) {
		    	    	slPartName = FrameworkUtil.split(strFile, DOT);
						strPartName = slPartName.elementAt(0);
						
					}
					

					elemTemp = doc.createElement(STR_SOURCE);
					Element elemTemp3dxml = doc.createElement(DC_IDENTIFIER);
					elemTemp3dxml.setTextContent(strFile);
					elemTemp.appendChild(elemTemp3dxml);
					Element elemTemp3dxmlTitle = doc.createElement(DC_TITLE);
					elemTemp3dxmlTitle.setTextContent(strFile);
					elemTemp.appendChild(elemTemp3dxmlTitle);
					
					Element elemTemp3dxmlExtent = doc.createElement(DCTERMS_EXTENT);
					elemTemp3dxmlExtent.setTextContent(""+Files.size(Paths.get(file.getAbsolutePath()))+"");
					elemTemp.appendChild(elemTemp3dxmlExtent);
					
					Element elemTemp3dxmlFormat = doc.createElement(DC_FORMAT);
					elemTemp3dxmlFormat.setTextContent(STEP);
					elemTemp.appendChild(elemTemp3dxmlFormat);
					
					Element elemTempConformsTo = doc.createElement("dcterms:conformsTo");
					elemTempConformsTo.setTextContent("STEP BOM File");
					elemTemp.appendChild(elemTempConformsTo);
					
					// getting the system date
			         Date date = new Date();
			           
			         // getting the object of the Timestamp class
			         Timestamp ts = new Timestamp(date.getTime());
			         
			         SimpleDateFormat formatter  = new SimpleDateFormat("MM/dd/yyyy h:mm:ss a");
					
					Element elemTemp3dxmlCreated = doc.createElement(DCTERMS_CREATED);
					elemTemp3dxmlCreated.setTextContent(formatter.format(ts));
					elemTemp.appendChild(elemTemp3dxmlCreated);
					
					Element elemTemp3dxmlModified = doc.createElement(DCTERMS_MODIFIED);
					elemTemp3dxmlModified.setTextContent(formatter.format(ts));
					elemTemp.appendChild(elemTemp3dxmlModified);
					
					Element elemTempOwner = doc.createElement(STR_OWNER);
					elemTempOwner.setAttribute(KEY_REF, ORG_BOEING);
					elemTemp.appendChild(elemTempOwner);
					appendCADManifestUnderPackageManifest(lFileList,strFile,strPartName,elemTemp,doc,strFilePath);
					appendSTEPChildSource(context,doc,strFile,elemTemp,file,hmMap);
					modelPart.appendChild(elemTemp);
					
				}
			}
		}
		
	}catch (Exception e) {
		e.printStackTrace();
	}
	
}

private void appendCADManifestUnderPackageManifest(List<File> lFileList,String strFile,String strPartName,Element elemTemp,Document doc,String strFilePath) throws Exception {
	
	String strConsumApp = null;
	
	if(strFile.contains(EXT_SMALL_3DXML))
		strConsumApp = "3DX 2026x";
	else
		strConsumApp = STEP;
	
	if ((lFileList != null)&& (lFileList.size() > 0)) {
		for (File fileXML : lFileList) {
			strFile = fileXML.getName();
			
			if(strFile!=null && strFile.contains("CADManifest") && strFile.contains(strPartName) && strFile.contains(XML_EXTENSION) && fileXML.exists() && !fileXML.isDirectory()) {
				
				Path filePath = Paths.get(strFilePath+File.separator+strFile); 
				
				String fileContent = Files.readString(filePath);
				fileContent = fileContent.trim();
				fileContent = fileContent.replace(XML_HEADER, "");
				fileContent = fileContent.replace("<CADManifest xmlns=\"http://www.mossec.org/manifests/1.0\" xmlns:xsi=\"http://www.w3.org/2001/XMLSchema-instance\" xsi:schemaLocation=\"http://www.mossec.org/manifests/1.0 schema.xsds\">", "<tdp:CADManifest>");
				fileContent = fileContent.replace("</CADManifest>","</tdp:CADManifest>");
				fileContent = updateNode(fileContent, "ConsumingApplication", strConsumApp);
				fileContent = fileContent.replace(XML_HEADER, "");
				fileContent = fileContent.trim();
				DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
		        DocumentBuilder builder = factory.newDocumentBuilder();
		        
		        Document newDoc = builder.parse(new InputSource(new StringReader(fileContent)));
		        
		        Node importedNode = doc.importNode(newDoc.getDocumentElement(), true);
		        
		        elemTemp.appendChild(importedNode);
		        
			}
		}
	}
	
}

private void appendSTEPChildSource(Context context,Document doc,String sFileName,Element elemTemp,File file,Map hmMap) throws Exception {
	
	try {
		
		Element elemTempSourceEntities = doc.createElement("SourceEntities");
		Element elemTempSourceRelations = doc.createElement("SourceRelations");
		appendSourceEntities(context,doc,hmMap,elemTempSourceEntities,elemTempSourceRelations);
		elemTemp.appendChild(elemTempSourceEntities);
		elemTemp.appendChild(elemTempSourceRelations);	
		
	}catch (Exception e) {
		e.printStackTrace();
	}
	
}

public String updateNode(String xmlString, String tagName, String newValue) throws Exception {
    DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
    factory.setNamespaceAware(false);
    factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
    Document doc = factory.newDocumentBuilder()
                          .parse(new InputSource(new StringReader(xmlString)));

    NodeList nodes = doc.getElementsByTagName(tagName);
    if (nodes.getLength() == 0) {
        throw new RuntimeException("<" + tagName + "> not found in XML.");
    }
    nodes.item(0).setTextContent(newValue);

    Transformer t = TransformerFactory.newInstance().newTransformer();
    t.setOutputProperty(OutputKeys.OMIT_XML_DECLARATION, "no");
    t.setOutputProperty(OutputKeys.ENCODING, "UTF-8");
    t.setOutputProperty(OutputKeys.INDENT, "no");
    StringWriter w = new StringWriter();
    t.transform(new DOMSource(doc), new StreamResult(w));
    return w.toString();
}

private void get3DXMLFileZipFiles(Context context, Document doc, String strFile, String strFilePath,
        Element elemTempChildSources, Map hmMap) throws Exception {

    String sFileLocation = strFilePath + FORWARD_SLASH + strFile;

    // Emit the top-level .3dxml entry first (same as append3DXMLFilesInfoExportReport did)
    if (strFile.contains(EXT_SMALL_3DXML) || strFile.contains(EXT_STP) || strFile.contains(EXT_STPX)
            || strFile.contains(EXT_STEP) || strFile.contains(EXT_STEPX)) {
        append3DXMLFilesInfoExportReport(doc, strFile, elemTempChildSources);
    }

    // Read the ZIP central directory — no decompression, no temp copy, near-instant
    try (ZipFile zipFile = new ZipFile(sFileLocation)) {
        Enumeration<? extends ZipEntry> entries = zipFile.entries();
        while (entries.hasMoreElements()) {
            ZipEntry entry = entries.nextElement();
            if (entry.isDirectory()) continue;

            String sFileName = Paths.get(entry.getName()).getFileName().toString();
            if (sFileName == null || sFileName.isEmpty()) continue;

            // Skip the .json and .zip entries that the old code deleted
            if (sFileName.contains(EXT_JSON) || (sFileName.contains(EXT_SMALL_ZIP) && !sFileName.contains("prd-"))) continue;

            if (sFileName.contains(".3DRep") || sFileName.contains("3DShape.xsd")
                    || sFileName.contains("PRODUCT.3dxml")) {
                // append3DXMLFilesInfo needs a File for Files.size(); create a lightweight
                // proxy using the ZipEntry's known size — avoids touching the filesystem.
                appendChildSourceEntry(context, doc, sFileName, elemTempChildSources, entry.getSize(), hmMap);
            } else {
                append3DXMLFilesInfoOthers(doc, sFileName, elemTempChildSources, null);
            }
        }
    } catch (Exception e) {
        e.printStackTrace();
    }
}

private void append3DXMLFilesInfoExportReport(Document doc, String sFileName, Element elemTempChildSources) throws Exception {
	try {
		String strFormat = null;
		if(UIUtil.isNotNullAndNotEmpty(sFileName) && sFileName.contains(EXT_SMALL_3DXML)) {
			strFormat = CAPITAL_ZIP;
		}
		else if(UIUtil.isNotNullAndNotEmpty(sFileName) && sFileName.contains(EXT_STP)) {
			strFormat = STEP;
		}
		else if(UIUtil.isNotNullAndNotEmpty(sFileName) && sFileName.contains(EXT_STPX)) {
			strFormat = "STEPX";
		}
		else if(UIUtil.isNotNullAndNotEmpty(sFileName) && sFileName.contains(EXT_STEP)) {
			strFormat = STEP;
		}
		else if(UIUtil.isNotNullAndNotEmpty(sFileName) && sFileName.contains(EXT_STEPX)) {
			strFormat = "STEPX";
		}
		
		Element elemTemp = doc.createElement(STR_SOURCE);
		Element elemTemp3dxml = doc.createElement(DC_IDENTIFIER);
		elemTemp3dxml.setTextContent(sFileName);
		elemTemp.appendChild(elemTemp3dxml);
		Element elemTemp3dxmlTitle = doc.createElement(DC_TITLE);
		elemTemp3dxmlTitle.setTextContent(sFileName);
		elemTemp.appendChild(elemTemp3dxmlTitle);
		
		Element elemTemp3dxmlExtent = doc.createElement(DCTERMS_EXTENT);
		elemTemp3dxmlExtent.setTextContent("0");
		elemTemp.appendChild(elemTemp3dxmlExtent);
		
		Element elemTemp3dxmlFormat = doc.createElement(DC_FORMAT);
		elemTemp3dxmlFormat.setTextContent(strFormat);
		
		elemTemp.appendChild(elemTemp3dxmlFormat);
		
		elemTempChildSources.appendChild(elemTemp);
		
	}catch (Exception e) {
		e.printStackTrace();
	}
	
}

private void append3DXMLFilesInfoOthers(Document doc, String sFileName, Element elemTempChildSources, File file) throws Exception {
	try {
		Element elemTemp = doc.createElement(STR_SOURCE);
		Element elemTemp3dxml = doc.createElement(DC_IDENTIFIER);
		elemTemp3dxml.setTextContent(sFileName);
		elemTemp.appendChild(elemTemp3dxml);
		Element elemTemp3dxmlTitle = doc.createElement(DC_TITLE);
		elemTemp3dxmlTitle.setTextContent(sFileName);
		elemTemp.appendChild(elemTemp3dxmlTitle);
		
		Element elemTemp3dxmlExtent = doc.createElement(DCTERMS_EXTENT);
		elemTemp3dxmlExtent.setTextContent("0");
		elemTemp.appendChild(elemTemp3dxmlExtent);
		
		Element elemTemp3dxmlFormat = doc.createElement(DC_FORMAT);
		if(sFileName.contains(XML_EXTENSION) || sFileName.contains("CATMaterialDisciplines.3dxml"))
			elemTemp3dxmlFormat.setTextContent(XML);
		else
			elemTemp3dxmlFormat.setTextContent(STR_STRING);
		
		elemTemp.appendChild(elemTemp3dxmlFormat);
		
		elemTempChildSources.appendChild(elemTemp);
		
	}catch (Exception e) {
		e.printStackTrace();
	}
	
}


/**
 * Equivalent to {@link #append3DXMLFilesInfo} but uses a pre-known {@code entrySize}
 * (from the ZipEntry central directory) instead of calling Files.size() on a
 * physically extracted file.  Used by the new zero-copy get3DXMLFileZipFiles path.
 */
private void appendChildSourceEntry(Context context, Document doc, String sFileName, Element elemTempChildSources,
        long entrySize, Map hmMap) throws Exception {
    try {
        Element elemTemp = doc.createElement(STR_SOURCE);

        Element elemTemp3dxml = doc.createElement(DC_IDENTIFIER);
        elemTemp3dxml.setTextContent(sFileName);
        elemTemp.appendChild(elemTemp3dxml);

        Element elemTemp3dxmlTitle = doc.createElement(DC_TITLE);
        elemTemp3dxmlTitle.setTextContent(sFileName);
        elemTemp.appendChild(elemTemp3dxmlTitle);

        Element elemTemp3dxmlExtent = doc.createElement(DCTERMS_EXTENT);
        elemTemp3dxmlExtent.setTextContent(String.valueOf(entrySize));
        elemTemp.appendChild(elemTemp3dxmlExtent);

        Element elemTemp3dxmlFormat = doc.createElement(DC_FORMAT);
        if (sFileName.contains(XML_EXTENSION) || sFileName.contains(EXT_SMALL_3DXML) || sFileName.contains(".xsd"))
            elemTemp3dxmlFormat.setTextContent(XML);
        else
            elemTemp3dxmlFormat.setTextContent(STR_STRING);
        elemTemp.appendChild(elemTemp3dxmlFormat);

        // PRODUCT.3dxml is a BOM — keep the conformsTo + SourceEntities structure
        // Note: appendSourceEntities does its own PLM query, not file I/O, so it is
        // unaffected by the zip-reading optimisation.
        if (sFileName.contains("PRODUCT.3dxml")) {
            Element elemTempConformsTo = doc.createElement("dcterms:conformsTo");
            elemTempConformsTo.setTextContent("3DXML BOM File");
            elemTemp.appendChild(elemTempConformsTo);
			
			Element elemTempSourceEntities = doc.createElement("SourceEntities");
			Element elemTempSourceRelations = doc.createElement("SourceRelations");
			appendSourceEntities(context,doc,hmMap,elemTempSourceEntities,elemTempSourceRelations);
			elemTemp.appendChild(elemTempSourceEntities);
			elemTemp.appendChild(elemTempSourceRelations);
        }

        elemTempChildSources.appendChild(elemTemp);
    } catch (Exception e) {
        e.printStackTrace();
    }
}

private void appendSourceEntities(Context context,Document doc, Map hmMap, Element elemTempSourceEntities, Element elemTempSourceRelations)  throws Exception{
	try {
		StringList objectSelects = new StringList();
	    objectSelects.add(TYPE);
	    objectSelects.add(KEY_PHYSICALID);
	    objectSelects.add(NAME);
	    objectSelects.add(REVISION);
	    objectSelects.add(CURRENT);
	    objectSelects.add(OWNER);
	    objectSelects.add(ORGANIZATION);
	    objectSelects.add(ORIGINATED);
	    objectSelects.add("attribute[RepoPrivilege]");
	    objectSelects.add("attribute[PLMEntity.V_Name]");
	    objectSelects.add("to[TDP_PackageContent]");
	    objectSelects.add("to[VPMInstance].from.physicalid");
		objectSelects.add("to[VPMInstance].from.name");
		objectSelects.add("to[VPMRepInstance].from.physicalid");
		objectSelects.add("to[VPMRepInstance].from.name");
		
		DomainObject domObj = DomainObject.newInstance(context, (String)hmMap.get(KEY_PHYSICALID));
        ContextUtil.pushContext(context, USER_AGENT,DomainConstants.EMPTY_STRING, DomainConstants.EMPTY_STRING);
        MapList mlDocItem = domObj.getRelatedObjects(context, // context
   				"TDP_PackagePublication", // relPatern
   				"TDP_CollaborationPackage", // typePattern
   				objectSelects, // busSelects
   				null, // relSelects
   				true, //
   				false, //
   				(short) 1, //
   				EMPTY,
   				EMPTY, 
   				0);
        
		int mlLen = mlDocItem.size();
		
		if(mlLen>0) {
			getPackageContentFromPublication(context,mlDocItem,mlLen,objectSelects,doc, hmMap, elemTempSourceEntities, elemTempSourceRelations);
		}
        
        ContextUtil.popContext(context);
		
	}catch(Exception e) {
		e.printStackTrace();
	}
	
}


private void getPackageContentFromPublication(Context context,MapList mlDocItem,int mlLen,StringList objectSelects,Document doc, Map hmMap, Element elemTempSourceEntities, Element elemTempSourceRelations) throws Exception {
	int mlChildLen = 0;
	Map hmTempMap = null;
	MapList mlChildItem = null;
	DomainObject domObj = null;
	for(int i=0;i<mlLen;i++) {
		hmTempMap = (Map)mlDocItem.get(i);
		domObj = DomainObject.newInstance(context, (String)hmTempMap.get(KEY_PHYSICALID));
		mlChildItem = domObj.getRelatedObjects(context, // context
				REL_PACKAGE_CONTENT, // relPatern
				DomainConstants.QUERY_WILDCARD, // typePattern
				objectSelects, // busSelects
				null, // relSelectss
				false, //
				true, //
				(short) 1, //
				EMPTY,
				EMPTY, 
				0);
		
		
		mlChildLen = mlChildItem.size();
		if(mlChildLen>0) {
			appendSourceMechanicalComponent(context,doc, hmMap, elemTempSourceEntities,mlChildItem,elemTempSourceRelations);
		}
		
	}
	
}

private void appendSourceMechanicalComponent(Context context, Document doc, Map hmMap, Element elemTempSourceEntities,MapList mlDocItem, Element elemTempSourceRelations) throws Exception {
	
		DomainObject domObj = null;	
		StringList objectSelects = new StringList();
	    objectSelects.add(TYPE);
	    objectSelects.add(KEY_PHYSICALID);
	    objectSelects.add(NAME);
	    objectSelects.add(REVISION);
	    objectSelects.add(CURRENT);
	    objectSelects.add(OWNER);
	    objectSelects.add(ORGANIZATION);
	    objectSelects.add(ORIGINATED);
	    objectSelects.add("attribute[RepoPrivilege]");
	    objectSelects.add("attribute[PLMEntity.V_Name]");
	    objectSelects.add("to[TDP_PackageContent]");
	    objectSelects.add("to[VPMInstance].from.physicalid");
		objectSelects.add("to[VPMInstance].from.name");
		objectSelects.add("to[VPMRepInstance].from.physicalid");
		objectSelects.add("to[VPMRepInstance].from.name");
		objectSelects.add("to[BundleFastenerInstance].from.physicalid");
		objectSelects.add("to[BundleFastenerInstance].from.name");
		objectSelects.add("to[PLMFst_FlexibleFastenerInstance].from.physicalid");
		objectSelects.add("to[PLMFst_FlexibleFastenerInstance].from.name");
		
		StringList relSelects = new StringList();
	    relSelects.add(DomainConstants.SELECT_RELATIONSHIP_ID);
	    relSelects.add(DomainConstants.SELECT_LEVEL);
	    Map hmTempMap = null;
	    MapList mlChildItem = null;
		try {
			int mlLen = mlDocItem.size();
			int mlChildLen = 0;
			if(mlLen>0) {
				for(int i=0;i<mlLen;i++) {
					hmTempMap = (Map)mlDocItem.get(i);
					
					Element elemTempPart = doc.createElement("MechanicalComponent");
					elemTempPart.setAttribute(ID, (String)hmTempMap.get(KEY_PHYSICALID));
					elemTempPart.setAttribute(KEY, "MechanicalComponent."+(String)hmTempMap.get(NAME));
					Element elemTempPart1 = doc.createElement(DC_IDENTIFIER);
					elemTempPart1.setTextContent((String)hmTempMap.get(KEY_PHYSICALID));
					elemTempPart.appendChild(elemTempPart1);
					
					Element elemTempPart2 = doc.createElement(NUMBER);
					elemTempPart.appendChild(elemTempPart2);
					
					Element elemTempPart3 = doc.createElement(DC_TITLE);
					elemTempPart3.setTextContent((String)hmTempMap.get(NAME));
					elemTempPart.appendChild(elemTempPart3);
					
					Element elemTempPart4 = doc.createElement(TYPE);
					elemTempPart4.setTextContent((String)hmTempMap.get(TYPE));
					elemTempPart.appendChild(elemTempPart4);
					
					Element elemTempPart5 = doc.createElement(DATE_TIME);
		
					 // getting the system date
					Date date = new Date((String)hmTempMap.get(ORIGINATED));
					 
				   // getting the object of the Timestamp class
					Timestamp ts = new Timestamp(date.getTime());
				   
					SimpleDateFormat formatter  = new SimpleDateFormat(YYYY_MM_DD_T_HH_MM_SS_Z);
				   
					elemTempPart5.setTextContent(formatter.format(ts));
					elemTempPart.appendChild(elemTempPart5);
					
					Element elemTempPart6 = doc.createElement(REVISION);
					elemTempPart6.setTextContent((String)hmTempMap.get(REVISION));
					elemTempPart.appendChild(elemTempPart6);
					
					elemTempSourceEntities.appendChild(elemTempPart);
					
					getPartConnectedInstances(context, domObj,objectSelects, relSelects, hmTempMap, doc, elemTempSourceEntities, elemTempSourceRelations);
			
				}
					    
			}
		
		
	} catch(Exception e) {
		e.printStackTrace();
	}
	
}



private void getPartConnectedInstances(Context context, DomainObject domObj,StringList objectSelects, StringList  relSelects,Map hmTempMap,Document doc, Element elemTempSourceEntities, Element elemTempSourceRelations) throws Exception {
	MapList mlChildItem = null;
	int mlChildLen = 0;
	domObj = DomainObject.newInstance(context, (String)hmTempMap.get(KEY_PHYSICALID));
	mlChildItem = domObj.getRelatedObjects(context, // context
			"VPMInstance,VPMRepInstance,BundleFastenerInstance,PLMFst_FlexibleFastenerInstance", // relPatern
			DomainConstants.QUERY_WILDCARD, // typePattern
			objectSelects, // busSelects
			relSelects, // relSelectss
			false, //
			true, //
			(short) 0, //
			EMPTY,
			EMPTY, 
			0);
	
	
	mlChildLen = mlChildItem.size();
	System.out.println("mlChildLen:::::3973:::::::::::::::::"+mlChildLen);
	System.out.println("mlChildLen:::::3973:::::::::::::::::"+mlChildItem);
	
	if(mlChildLen>0) {
		for(int ii=0;ii<mlChildLen;ii++) {
			hmTempMap = (Map)mlChildItem.get(ii);
			appendSourceMechanicalComponentPackagePartChild(context,doc, hmTempMap, elemTempSourceEntities,elemTempSourceRelations,mlChildItem);
		}
	}
	
}

private void appendSourceMechanicalComponentPackagePartChild(Context context, Document doc, Map hmTempMap,
		Element elemTempSourceEntities, Element elemTempSourceRelations,MapList mlChildItem) throws Exception{
	try {
		Element elemTempPart = doc.createElement("MechanicalComponent");
		elemTempPart.setAttribute(ID, (String)hmTempMap.get(KEY_PHYSICALID));
		elemTempPart.setAttribute(KEY, "MechanicalComponent."+(String)hmTempMap.get(NAME));
		Element elemTempPart1 = doc.createElement(DC_IDENTIFIER);
		elemTempPart1.setTextContent((String)hmTempMap.get(KEY_PHYSICALID));
		elemTempPart.appendChild(elemTempPart1);
		
		Element elemTempPart2 = doc.createElement(NUMBER);
		elemTempPart.appendChild(elemTempPart2);
		
		Element elemTempPart3 = doc.createElement(DC_TITLE);
		elemTempPart3.setTextContent((String)hmTempMap.get(NAME));
		elemTempPart.appendChild(elemTempPart3);
		
		Element elemTempPart4 = doc.createElement(TYPE);
		elemTempPart4.setTextContent((String)hmTempMap.get(TYPE));
		elemTempPart.appendChild(elemTempPart4);
		
		Element elemTempPart5 = doc.createElement(DATE_TIME);
		
		 // getting the system date
        Date date = new Date((String)hmTempMap.get(ORIGINATED));
         
       // getting the object of the Timestamp class
        Timestamp ts = new Timestamp(date.getTime());
       
        SimpleDateFormat formatter  = new SimpleDateFormat(YYYY_MM_DD_T_HH_MM_SS_Z);
       
		elemTempPart5.setTextContent(formatter.format(ts));
		elemTempPart.appendChild(elemTempPart5);
		
		Element elemTempPart6 = doc.createElement(REVISION);
		elemTempPart6.setTextContent((String)hmTempMap.get(REVISION));
		elemTempPart.appendChild(elemTempPart6);
		
		elemTempSourceEntities.appendChild(elemTempPart);
		
		Element elemTempRelPart = doc.createElement("MechanicalComponentPartOfMechanicalComponent");
		
		Element elemTempRelPart1 = doc.createElement("SubjectMechanicalComponent");
		elemTempRelPart1.setAttribute(KEY_REF, "MechanicalComponent."+(String)hmTempMap.get(NAME));
		elemTempRelPart1.setAttribute("idRef", ""+(String)hmTempMap.get(KEY_PHYSICALID));
		elemTempRelPart.appendChild(elemTempRelPart1);
		
		Element elemTempRelPart2 = doc.createElement("ObjectMechanicalComponent");
		
		
		StringList slId = null;
		StringList slToId = null;
		StringList slName = null;
		DomainObject dobj = null;
		int slLen = 0;
		int slToLen = 0;
		String sLevel = null;
		Map hmParent = null;
		
		sLevel = (String)hmTempMap.get("level");
		if(UIUtil.isNotNullAndNotEmpty(sLevel) && Integer.parseInt(sLevel)>0)
			hmParent = getParentLevelDetails(sLevel,mlChildItem);
		else
			hmParent = new HashMap();
		
		System.out.println("Parent Info Map:::::::::::::"+hmParent);
		if(hmTempMap.get("to[VPMInstance].from.physicalid") != null && hmTempMap.get("to[VPMInstance].from.physicalid") instanceof StringList) {
			slId = (StringList)hmTempMap.get("to[VPMInstance].from.physicalid");
			slName = (StringList)hmTempMap.get("to[VPMInstance].from.name");
			slLen = slId.size();
			for(int i=0;i<slLen;i++) {
				if(hmParent!=null && !hmParent.isEmpty() && hmParent.containsKey((String)slId.get(i))) {
					dobj = DomainObject.newInstance(context, (String)slId.get(i));
					elemTempRelPart2.setAttribute(KEY_REF, "MechanicalComponent."+(String)hmParent.get((String)slId.get(i)));
				    elemTempRelPart2.setAttribute("idRef", ""+(String)slId.get(i));
				}
			}
		} else if(hmTempMap.get("to[VPMRepInstance].from.physicalid") != null && hmTempMap.get("to[VPMRepInstance].from.physicalid") instanceof StringList) {
			slId = (StringList)hmTempMap.get("to[VPMRepInstance].from.physicalid");
			slName = (StringList)hmTempMap.get("to[VPMRepInstance].from.name");
			slLen = slId.size();
			for(int i=0;i<slLen;i++) {
				if(hmParent!=null && !hmParent.isEmpty() && hmParent.containsKey((String)slId.get(i))) {
					dobj = DomainObject.newInstance(context, (String)slId.get(i));
					elemTempRelPart2.setAttribute(KEY_REF, "MechanicalComponent."+(String)hmParent.get((String)slId.get(i)));
				    elemTempRelPart2.setAttribute("idRef", ""+(String)slId.get(i));
				}
			}
		} else if(hmTempMap.get("to[BundleFastenerInstance].from.physicalid") != null && hmTempMap.get("to[BundleFastenerInstance].from.physicalid") instanceof StringList) {
			slId = (StringList)hmTempMap.get("to[BundleFastenerInstance].from.physicalid");
			slName = (StringList)hmTempMap.get("to[BundleFastenerInstance].from.name");
			slLen = slId.size();
			for(int i=0;i<slLen;i++) {
				if(hmParent!=null && !hmParent.isEmpty() && hmParent.containsKey((String)slId.get(i))) {
					dobj = DomainObject.newInstance(context, (String)slId.get(i));
					elemTempRelPart2.setAttribute(KEY_REF, "MechanicalComponent."+(String)hmParent.get((String)slId.get(i)));
				    elemTempRelPart2.setAttribute("idRef", ""+(String)slId.get(i));
				}
			}
		} else if(hmTempMap.get("to[PLMFst_FlexibleFastenerInstance].from.physicalid") != null && hmTempMap.get("to[PLMFst_FlexibleFastenerInstance].from.physicalid") instanceof StringList) {
			slId = (StringList)hmTempMap.get("to[PLMFst_FlexibleFastenerInstance].from.physicalid");
			slName = (StringList)hmTempMap.get("to[PLMFst_FlexibleFastenerInstance].from.name");
			slLen = slId.size();
			for(int i=0;i<slLen;i++) {
				if(hmParent!=null && !hmParent.isEmpty() && hmParent.containsKey((String)slId.get(i))) {
					dobj = DomainObject.newInstance(context, (String)slId.get(i));
					elemTempRelPart2.setAttribute(KEY_REF, "MechanicalComponent."+(String)hmParent.get((String)slId.get(i)));
				    elemTempRelPart2.setAttribute("idRef", ""+(String)slId.get(i));
				}
			}
		}
		else {
			if (UIUtil.isNotNullAndNotEmpty((String)hmTempMap.get("to[VPMRepInstance].from.physicalid"))) {
		        elemTempRelPart2.setAttribute(KEY_REF, "MechanicalComponent."+(String)hmTempMap.get("to[VPMRepInstance].from.name"));
		        elemTempRelPart2.setAttribute("idRef", ""+(String)hmTempMap.get("to[VPMRepInstance].from.physicalid"));
		    } else if (UIUtil.isNotNullAndNotEmpty((String)hmTempMap.get("to[VPMInstance].from.physicalid"))) {
		        elemTempRelPart2.setAttribute(KEY_REF, "MechanicalComponent."+(String)hmTempMap.get("to[VPMInstance].from.name"));
		        elemTempRelPart2.setAttribute("idRef", ""+(String)hmTempMap.get("to[VPMInstance].from.physicalid"));
		    } else if (UIUtil.isNotNullAndNotEmpty((String)hmTempMap.get("to[BundleFastenerInstance].from.physicalid"))) {
		        elemTempRelPart2.setAttribute(KEY_REF, "MechanicalComponent."+(String)hmTempMap.get("to[BundleFastenerInstance].from.name"));
		        elemTempRelPart2.setAttribute("idRef", ""+(String)hmTempMap.get("to[BundleFastenerInstance].from.physicalid"));
		    } else if (UIUtil.isNotNullAndNotEmpty((String)hmTempMap.get("to[PLMFst_FlexibleFastenerInstance].from.physicalid"))) {
		        elemTempRelPart2.setAttribute(KEY_REF, "MechanicalComponent."+(String)hmTempMap.get("to[PLMFst_FlexibleFastenerInstance].from.name"));
		        elemTempRelPart2.setAttribute("idRef", ""+(String)hmTempMap.get("to[PLMFst_FlexibleFastenerInstance].from.physicalid"));
		    }
		}
		
		
		boolean isKeyMissingOrEmpty = !elemTempRelPart2.hasAttribute(KEY_REF) || !elemTempRelPart2.hasAttribute("idRef");
		
		if(!isKeyMissingOrEmpty) {
			elemTempRelPart.appendChild(elemTempRelPart2);
		}
		
		elemTempSourceRelations.appendChild(elemTempRelPart);
		
	}catch(Exception e) {
		e.printStackTrace();
	}
	
}



private Map getParentLevelDetails(String sLevel, MapList mlChildItem) throws Exception {
	Map hmMap = new HashMap();
	int mlsize = mlChildItem.size();
	Map hmTempMap = null;
	String strLevel = null;
	if(mlsize>0) {
		int iLevel = Integer.parseInt(sLevel) - 1;
		for(int i=0;i<mlsize;i++) {
			hmTempMap = (Map)mlChildItem.get(i);
			strLevel = (String)hmTempMap.get("level");
			if(iLevel == Integer.parseInt(strLevel)) {
				hmMap.put((String)hmTempMap.get("physicalid"), (String)hmTempMap.get("name"));
			}
		}
	}
	return hmMap;
}

public void appendView(Context context, Document doc, Map hmMap, Element modelPart) throws Exception {
	try {
		Element elemTemp = doc.createElement(VIEW);
		Element elemTemp1 = doc.createElement(DC_TITLE);
		elemTemp1.setTextContent("Mechanical Component");
		elemTemp.appendChild(elemTemp1);
		Element elemTemp2 = doc.createElement(NODES);
		
		appendViewNodes(context,doc,hmMap,elemTemp2);
		elemTemp.appendChild(elemTemp2);
		
        modelPart.appendChild(elemTemp);
        
	}catch(Exception e) {
		e.printStackTrace();
	}
	
}

private void appendViewNodes(Context context, Document doc, Map hmMap, Element elemTemp2) throws Exception {
	try {
		StringList objectSelects = new StringList();
	    objectSelects.add(TYPE);
	    objectSelects.add(KEY_PHYSICALID);
	    objectSelects.add(NAME);
	    objectSelects.add(REVISION);
	    objectSelects.add(CURRENT);
	    objectSelects.add(OWNER);
	    objectSelects.add(ORGANIZATION);
	    objectSelects.add(ORIGINATED);
	    objectSelects.add("attribute[RepoPrivilege]");
	    objectSelects.add("attribute[PLMEntity.V_Name]");
	    objectSelects.add("to[TDP_PackageContent]");
	    objectSelects.add("to[VPMInstance].from.physicalid");
		objectSelects.add("to[VPMInstance].from.name");
		objectSelects.add("to[VPMRepInstance].from.physicalid");
		objectSelects.add("to[VPMRepInstance].from.name");
	        
	        DomainObject domObj = DomainObject.newInstance(context, (String)hmMap.get(KEY_PHYSICALID));
	        ContextUtil.pushContext(context, USER_AGENT,DomainConstants.EMPTY_STRING, DomainConstants.EMPTY_STRING);
	        MapList mlDocItem = domObj.getRelatedObjects(context, // context
	   				"TDP_PackagePublication", // relPatern
	   				"TDP_CollaborationPackage", // typePattern
	   				objectSelects, // busSelects
	   				null, // relSelects
	   				true, //
	   				false, //
	   				(short) 1, //
	   				EMPTY,
	   				EMPTY, 
	   				0);
	        int mlDocSize = mlDocItem.size();
	        
	        if(mlDocSize>0) {
	        	appendNodeViewsFroCadModel(context,domObj,mlDocSize,doc,elemTemp2,mlDocItem,objectSelects);
	        }
	        
	        //V4 Add CadManifest.html file link into Node
	        Element elemTemp3 = doc.createElement(NODE);
        	elemTemp3.setAttribute(KEY_REF, "/views/CADManifest.html");
        	elemTemp2.appendChild(elemTemp3);
        	Element elemTemp4 = doc.createElement(NODE);
        	elemTemp4.setAttribute(KEY_REF, "/views/DigitalDataPackage.html");
        	elemTemp2.appendChild(elemTemp4);
        	Element elemTemp5 = doc.createElement(NODE);
        	elemTemp5.setAttribute(KEY_REF, "/DigitalDataPackage.xml");
        	elemTemp2.appendChild(elemTemp5);
	        
	        ContextUtil.popContext(context);  
        
	}catch(Exception e) {
		e.printStackTrace();
	}
	
}



private void appendNodeViewsFroCadModel(Context context, DomainObject domObj, int mlDocSize, Document doc,Element elemTemp2,MapList mlDocItem,StringList objectSelects) throws Exception {
	Map hmMaps = null;
    MapList mlChildItem = null;
    int mlChildItemSize = 0;
    
    for(int i=0;i<mlDocSize;i++) {
    	hmMaps = (Map)mlDocItem.get(i);
    	
    	domObj = DomainObject.newInstance(context, (String)hmMaps.get(KEY_PHYSICALID));
		mlChildItem = domObj.getRelatedObjects(context, // context
				REL_PACKAGE_CONTENT, // relPatern
				"VPMReference", // typePattern
				objectSelects, // busSelects
				null, // relSelectss
				false, //
				true, //
				(short) 1, //
				EMPTY,
				EMPTY, 
				0);
    	
    	
		mlChildItemSize = mlChildItem.size();
		if(mlChildItemSize>0) {
			for(int ii=0;ii<mlChildItemSize;ii++) {
				hmMaps = (Map)mlChildItem.get(ii);
				Element elemTemp3 = doc.createElement(NODE);
	        	elemTemp3.setAttribute(KEY_REF, "MechanicalComponent."+(String)hmMaps.get(NAME));
	        	appendViewChildNodes(context,doc,elemTemp3,hmMaps);
	        	elemTemp2.appendChild(elemTemp3);
			}
		}
    }
}

private void appendViewChildNodes(Context context, Document doc, Element elemTemp3, Map hmMaps) throws Exception {
	StringList objectSelects = new StringList();
    objectSelects.add(TYPE);
    objectSelects.add(KEY_PHYSICALID);
    objectSelects.add(NAME);
    objectSelects.add(REVISION);
    objectSelects.add(CURRENT);
    objectSelects.add(OWNER);
    objectSelects.add(ORGANIZATION);
    objectSelects.add(ORIGINATED);
    objectSelects.add("attribute[RepoPrivilege]");
    objectSelects.add("attribute[PLMEntity.V_Name]");
    objectSelects.add("to[TDP_PackageContent]");
    objectSelects.add("to[VPMInstance].from.physicalid");
	objectSelects.add("to[VPMInstance].from.name");
	objectSelects.add("to[VPMRepInstance].from.physicalid");
	objectSelects.add("to[VPMRepInstance].from.name");
	objectSelects.add("to[BundleFastenerInstance].from.physicalid");
	objectSelects.add("to[BundleFastenerInstance].from.name");
	objectSelects.add("to[PLMFst_FlexibleFastenerInstance].from.physicalid");
	objectSelects.add("to[PLMFst_FlexibleFastenerInstance].from.name");
	
	StringList relSelects = new StringList();
    relSelects.add(DomainConstants.SELECT_RELATIONSHIP_ID);
    relSelects.add(DomainConstants.SELECT_LEVEL);
    Map hmTempMap = null;
    MapList mlChildItem = null;
    DomainObject domObj = null;
    int mlChildLen = 0;
	try {
		
		domObj = DomainObject.newInstance(context, (String)hmMaps.get(KEY_PHYSICALID));
		mlChildItem = domObj.getRelatedObjects(context, // context
				"VPMInstance,VPMRepInstance,BundleFastenerInstance,PLMFst_FlexibleFastenerInstance", // relPatern
				DomainConstants.QUERY_WILDCARD, // typePattern
				objectSelects, // busSelects
				relSelects, // relSelectss
				false, //
				true, //
				(short) 0, //
				EMPTY,
				EMPTY, 
				0);
		
		mlChildLen = mlChildItem.size();
		if(mlChildLen>0) {
			for(int ii=0;ii<mlChildLen;ii++) {
				hmTempMap = (Map)mlChildItem.get(ii);
				appendViewMechanicalComponentPackagePartChild(context,doc, hmTempMap, elemTemp3);
			}
		}
		
	}catch(Exception e) {
		e.printStackTrace();
	}
	
}



private void appendViewMechanicalComponentPackagePartChild(Context context, Document doc, Map hmTempMap,
		Element elemTemp3) throws Exception {
	try {
		Element elemTemp = doc.createElement(NODE);
		elemTemp.setAttribute(KEY_REF, "MechanicalComponent."+(String)hmTempMap.get(NAME));
    	elemTemp3.appendChild(elemTemp);
		
	}catch(Exception e) {
		e.printStackTrace();
	}
	
}



public void appendOrganizationUnit(Context context,Document doc, Map hmMap, Element modelPart,String strFilePath,String strName) throws Exception {

	try {
		
		Map<String,String> hmOrgNameNumber = getORGNameAndNumber();
				
		String sKey = null,svalue=null;
		StringList slOrgNameNumber = null;
		for (Map.Entry<String, String> entry : hmOrgNameNumber.entrySet()) {
			sKey = entry.getKey();
			svalue = entry.getValue();
            System.out.println("Key: " + entry.getKey() + ", Value: " + entry.getValue());
            slOrgNameNumber = FrameworkUtil.split(svalue, PIPE);
            
            Element elemTemp1 = doc.createElement(ORGANIZATION_UNIT);
            elemTemp1.setAttribute(KEY, ORG_PREFIX+sKey);
            Element elemTemp2 = doc.createElement(DC_IDENTIFIER);
            elemTemp1.appendChild(elemTemp2);
            
            Element elemTemp3 = doc.createElement(NUMBER);
            if(slOrgNameNumber!=null && !slOrgNameNumber.isEmpty())
            	elemTemp3.setTextContent(slOrgNameNumber.get(1));
            else
            	elemTemp3.setTextContent(EMPTY);
            
            elemTemp1.appendChild(elemTemp3);
            Element elemTemp4 = doc.createElement(DC_TITLE);
            if(slOrgNameNumber!=null && !slOrgNameNumber.isEmpty())
            	elemTemp4.setTextContent(slOrgNameNumber.get(0));
            else	
            	elemTemp4.setTextContent(EMPTY);
            
            elemTemp1.appendChild(elemTemp4);
            
            Element elemTemp5 = doc.createElement(MAIL);
            elemTemp1.appendChild(elemTemp5);
            
            Element elemTemp6 = doc.createElement(STREET);
            elemTemp1.appendChild(elemTemp6);
            
            Element elemTemp7 = doc.createElement(ZIP_CODE);
            elemTemp1.appendChild(elemTemp7);
            
            Element elemTemp8 = doc.createElement(CITY);
            elemTemp1.appendChild(elemTemp8);
            
            Element elemTemp9 = doc.createElement(COUNTRY);
            elemTemp1.appendChild(elemTemp9);
            
            modelPart.appendChild(elemTemp1);
            
        }
		
	} catch(Exception e) {
		e.printStackTrace();
	}
}


public void appendDictionary(Context context,Document doc, Map hmMap, Element modelPart,String strFilePath,String strName) throws Exception {

	try {
		Element elemTemp = doc.createElement(DICTIONARY_ENTITIES);
		
		Element elemRelTemp = doc.createElement(DICTIONARY_RELATIONS);
		
		String strFullName = (String)PersonUtil.getFullName(context, (String)hmMap.get(OWNER));
		StringList slFullName = FrameworkUtil.split(strFullName, " ");
		
		Element elemTempPerson = doc.createElement(PERSON);
		elemTempPerson.setAttribute(KEY, PERSON_DOT+(String)PersonUtil.getFullName(context, (String)hmMap.get(OWNER)));
		Element elemTempPerson1 = doc.createElement(DC_IDENTIFIER);
		elemTempPerson1.setTextContent((String)PersonUtil.getFullName(context, (String)hmMap.get(OWNER)));
		elemTempPerson.appendChild(elemTempPerson1);
		Element elemTempPerson2 = doc.createElement(NUMBER);
		elemTempPerson.appendChild(elemTempPerson2);
		Element elemTempPerson3 = doc.createElement(FIRSTNAME);
		if(UIUtil.isNotNullAndNotEmpty(slFullName.elementAt(0)))
			elemTempPerson3.setTextContent(slFullName.elementAt(0));
		else
			elemTempPerson3.setTextContent(EMPTY);
		elemTempPerson.appendChild(elemTempPerson3);
		
		Element elemTempPerson4 = doc.createElement(LASTNAME);
		if(UIUtil.isNotNullAndNotEmpty(slFullName.elementAt(1)))
			elemTempPerson4.setTextContent(slFullName.elementAt(1));
		else
			elemTempPerson4.setTextContent(EMPTY);
		elemTempPerson.appendChild(elemTempPerson4);
		
		Element elemTempPerson5 = doc.createElement(MAIL);
		elemTempPerson5.setTextContent((String)PersonUtil.getEmail(context, (String)hmMap.get(OWNER)));
		elemTempPerson.appendChild(elemTempPerson5);
		
		Element elemTempPerson6 = doc.createElement(STREET);
		elemTempPerson.appendChild(elemTempPerson6);
		
		Element elemTempPerson7 = doc.createElement(ZIP_CODE);
		elemTempPerson.appendChild(elemTempPerson7);
		
		Element elemTempPerson8 = doc.createElement(CITY);
		elemTempPerson.appendChild(elemTempPerson8);
		
		Element elemTempPerson9 = doc.createElement(COUNTRY);
		elemTempPerson.appendChild(elemTempPerson9);
		
		elemTemp.appendChild(elemTempPerson);
		
		appendPerson(context,doc, hmMap, elemTemp,strFilePath,strName);
		
        appendOrganizationUnit(context,doc, hmMap, elemTemp,strFilePath,strName);
        
        StringList objectSelects = new StringList();
        objectSelects.addAll(getPartsBusSelect());
    	objectSelects.addAll(busSelect());
        
        DomainObject domObj = DomainObject.newInstance(context, (String)hmMap.get(KEY_PHYSICALID));
        ContextUtil.pushContext(context, USER_AGENT,DomainConstants.EMPTY_STRING, DomainConstants.EMPTY_STRING);
        MapList mlDocItem = domObj.getRelatedObjects(context, // context
   				"TDP_PackagePublication", // relPatern
   				"TDP_CollaborationPackage", // typePattern
   				objectSelects, // busSelects
   				null, // relSelects
   				true, //
   				false, //
   				(short) 1, //
   				EMPTY,
   				EMPTY, 
   				0);
        
        
        
        int mlLen = mlDocItem.size();
		
		if(mlLen>0) {
			getDictionaryMechanicalComponent(mlLen, context, mlDocItem, domObj, objectSelects, doc, hmMap, elemTemp, strFilePath, strName, elemRelTemp);    
		}
        
        ContextUtil.popContext(context);
        modelPart.appendChild(elemTemp);
        modelPart.appendChild(elemRelTemp);
        
        
        Element elemTemp10 = doc.createElement(SOURCES);
        appendSources(context,doc,hmMap,elemTemp10, strFilePath,strName);
        modelPart.appendChild(elemTemp10);
		
	} catch(Exception e) {
		
		e.printStackTrace();
	}
	
}

public StringList getPartsBusSelect() throws Exception {
	StringList objectSelects = new StringList();
	objectSelects.add(TYPE);
	objectSelects.add(KEY_PHYSICALID);
	objectSelects.add(NAME);
	objectSelects.add(REVISION);
	objectSelects.add(CURRENT);
	objectSelects.add(OWNER);
	objectSelects.add(ORGANIZATION);
	objectSelects.add(ORIGINATED);
	objectSelects.add("attribute[RepoPrivilege]");
	objectSelects.add("attribute[PLMEntity.V_Name]");
	objectSelects.add("to[TDP_PackageContent]");
	objectSelects.add("to[VPMInstance].from.physicalid");
	objectSelects.add("to[VPMInstance].from.name");
	objectSelects.add("to[VPMRepInstance].from.physicalid");
	objectSelects.add("to[VPMRepInstance].from.name");
	
	return objectSelects;
}

private void getDictionaryMechanicalComponent(int mlLen,Context context, MapList mlDocItem, DomainObject domObj, StringList objectSelects, Document doc, Map hmMap,Element elemTemp, String strFilePath,
		String strName,Element elemRelTemp) throws Exception {
	int mlChildLen = 0;
	Map hmTempMap = null;
	MapList mlChildItem = null;
	
	for(int i=0;i<mlLen;i++) {
		hmTempMap = (Map)mlDocItem.get(i);
		domObj = DomainObject.newInstance(context, (String)hmTempMap.get(KEY_PHYSICALID));
		mlChildItem = domObj.getRelatedObjects(context, // context
				REL_PACKAGE_CONTENT, // relPatern
				"VPMReference", // typePattern
				objectSelects, // busSelects
				null, // relSelectss
				false, //
				true, //
				(short) 1, //
				EMPTY,
				EMPTY, 
				0);
		
		
		mlChildLen = mlChildItem.size();
		if(mlChildLen>0) {
			appendMechanicalComponent(context,doc, hmMap, elemTemp,strFilePath,strName,mlChildItem,elemRelTemp);
		}
		
	}
}

public void appendMechanicalComponent(Context context, Document doc, Map hmMap, Element elemTemp, String strFilePath,
		String strName, MapList mlDocItem,Element elemRelTemp) throws Exception {
	DomainObject domObj = null;
	
	StringList objectSelects = new StringList();
    objectSelects.add(TYPE);
    objectSelects.add(KEY_PHYSICALID);
    objectSelects.add(NAME);
    objectSelects.add(REVISION);
    objectSelects.add(CURRENT);
    objectSelects.add(OWNER);
    objectSelects.add(ORGANIZATION);
    objectSelects.add(ORIGINATED);
    objectSelects.add("attribute[RepoPrivilege]");
    objectSelects.add("attribute[PLMEntity.V_Name]");
    objectSelects.add("to[TDP_PackageContent]");
    objectSelects.add("to[VPMInstance].from.physicalid");
	objectSelects.add("to[VPMInstance].from.name");
	objectSelects.add("to[VPMRepInstance].from.physicalid");
	objectSelects.add("to[VPMRepInstance].from.name");
	objectSelects.add("to[BundleFastenerInstance].from.physicalid");
	objectSelects.add("to[BundleFastenerInstance].from.name");
	objectSelects.add("to[PLMFst_FlexibleFastenerInstance].from.physicalid");
	objectSelects.add("to[PLMFst_FlexibleFastenerInstance].from.name");
	
	StringList relSelects = new StringList();
    relSelects.add(DomainConstants.SELECT_RELATIONSHIP_ID);
    relSelects.add(DomainConstants.SELECT_LEVEL);
    Map hmTempMap = null;
    MapList mlChildItem = null;
	try {
		int mlLen = mlDocItem.size();
		int mlChildLen = 0;
		if(mlLen>0) {
			for(int i=0;i<mlLen;i++) {
				hmTempMap = (Map)mlDocItem.get(i);
				appendMechanicalComponentPackage(context,doc, hmTempMap, elemTemp,strFilePath,strName);
				
				domObj = DomainObject.newInstance(context, (String)hmTempMap.get(KEY_PHYSICALID));
				mlChildItem = domObj.getRelatedObjects(context, // context
						"VPMInstance,VPMRepInstance,BundleFastenerInstance,PLMFst_FlexibleFastenerInstance", // relPatern
						DomainConstants.QUERY_WILDCARD, // typePattern
						objectSelects, // busSelects
						relSelects, // relSelectss
						false, //
						true, //
						(short) 0, //
						EMPTY,
						EMPTY, 
						0);
				
				
				mlChildLen = mlChildItem.size();
				if(mlChildLen>0) {
					for(int ii=0;ii<mlChildLen;ii++) {
						hmTempMap = (Map)mlChildItem.get(ii);
						appendMechanicalComponentPackagePartChild(context,doc, hmTempMap, elemTemp,strFilePath,strName,elemRelTemp,mlChildItem);
					}
				}
				
				
			}
				    
		}
		
	}catch(Exception e){
		e.printStackTrace();
	}
	
}

private void appendMechanicalComponentPackagePartChild(Context context, Document doc, Map hmTempMap, Element elemTemp,
		String strFilePath, String strName, Element elemRelTemp, MapList mlChildItem) throws Exception {
	try {
		Element elemTempPart = doc.createElement("MechanicalComponent");
		elemTempPart.setAttribute(KEY, "MechanicalComponent."+(String)hmTempMap.get(NAME));
		Element elemTempPart1 = doc.createElement(DC_IDENTIFIER);
		elemTempPart1.setTextContent((String)hmTempMap.get(KEY_PHYSICALID));
		elemTempPart.appendChild(elemTempPart1);
		
		Element elemTempPart2 = doc.createElement(NUMBER);
		elemTempPart.appendChild(elemTempPart2);
		
		Element elemTempPart3 = doc.createElement(DC_TITLE);
		elemTempPart3.setTextContent((String)hmTempMap.get(NAME));
		elemTempPart.appendChild(elemTempPart3);
		
		Element elemTempPart4 = doc.createElement(TYPE);
		elemTempPart4.setTextContent((String)hmTempMap.get(TYPE));
		elemTempPart.appendChild(elemTempPart4);
		
		Element elemTempPart5 = doc.createElement(DATE_TIME);
		
		 // getting the system date
        Date date = new Date((String)hmTempMap.get(ORIGINATED));
         
       // getting the object of the Timestamp class
        Timestamp ts = new Timestamp(date.getTime());
       
        SimpleDateFormat formatter  = new SimpleDateFormat(YYYY_MM_DD_T_HH_MM_SS_Z);
       
		elemTempPart5.setTextContent(formatter.format(ts));
		elemTempPart.appendChild(elemTempPart5);
		
		Element elemTempPart6 = doc.createElement(REVISION);
		elemTempPart6.setTextContent((String)hmTempMap.get(REVISION));
		elemTempPart.appendChild(elemTempPart6);
		
		elemTemp.appendChild(elemTempPart);
		
		Element elemTempRelPart = doc.createElement("MechanicalComponentPartOfMechanicalComponent");
		
		Element elemTempRelPart1 = doc.createElement("SubjectMechanicalComponent");
		elemTempRelPart1.setAttribute(KEY_REF, "MechanicalComponent."+(String)hmTempMap.get(NAME));
		elemTempRelPart1.setAttribute("idRef", ""+(String)hmTempMap.get(KEY_PHYSICALID));
		elemTempRelPart.appendChild(elemTempRelPart1);
		
		Element elemTempRelPart2 = doc.createElement("ObjectMechanicalComponent");
		StringList slId = null;
		StringList slToId = null;
		StringList slName = null;
		DomainObject dobj = null;
		int slLen = 0;
		int slToLen = 0;
		String sLevel = null;
		Map hmParent = null;
		
		sLevel = (String)hmTempMap.get("level");
		if(UIUtil.isNotNullAndNotEmpty(sLevel) && Integer.parseInt(sLevel)>0)
			hmParent = getParentLevelDetails(sLevel,mlChildItem);
		else
			hmParent = new HashMap();
		
		System.out.println("Parent Info Map:::::::::::::"+hmParent);
		if(hmTempMap.get("to[VPMInstance].from.physicalid") != null && hmTempMap.get("to[VPMInstance].from.physicalid") instanceof StringList) {
			slId = (StringList)hmTempMap.get("to[VPMInstance].from.physicalid");
			slName = (StringList)hmTempMap.get("to[VPMInstance].from.name");
			slLen = slId.size();
			for(int i=0;i<slLen;i++) {
				if(hmParent!=null && !hmParent.isEmpty() && hmParent.containsKey((String)slId.get(i))) {
					dobj = DomainObject.newInstance(context, (String)slId.get(i));
					elemTempRelPart2.setAttribute(KEY_REF, "MechanicalComponent."+(String)hmParent.get((String)slId.get(i)));
				    elemTempRelPart2.setAttribute("idRef", ""+(String)slId.get(i));
				}
			}
		} else if(hmTempMap.get("to[VPMRepInstance].from.physicalid") != null && hmTempMap.get("to[VPMRepInstance].from.physicalid") instanceof StringList) {
			slId = (StringList)hmTempMap.get("to[VPMRepInstance].from.physicalid");
			slName = (StringList)hmTempMap.get("to[VPMRepInstance].from.name");
			slLen = slId.size();
			for(int i=0;i<slLen;i++) {
				if(hmParent!=null && !hmParent.isEmpty() && hmParent.containsKey((String)slId.get(i))) {
					dobj = DomainObject.newInstance(context, (String)slId.get(i));
					elemTempRelPart2.setAttribute(KEY_REF, "MechanicalComponent."+(String)hmParent.get((String)slId.get(i)));
				    elemTempRelPart2.setAttribute("idRef", ""+(String)slId.get(i));
				}
			}
		} else if(hmTempMap.get("to[BundleFastenerInstance].from.physicalid") != null && hmTempMap.get("to[BundleFastenerInstance].from.physicalid") instanceof StringList) {
			slId = (StringList)hmTempMap.get("to[BundleFastenerInstance].from.physicalid");
			slName = (StringList)hmTempMap.get("to[BundleFastenerInstance].from.name");
			slLen = slId.size();
			for(int i=0;i<slLen;i++) {
				if(hmParent!=null && !hmParent.isEmpty() && hmParent.containsKey((String)slId.get(i))) {
					dobj = DomainObject.newInstance(context, (String)slId.get(i));
					elemTempRelPart2.setAttribute(KEY_REF, "MechanicalComponent."+(String)hmParent.get((String)slId.get(i)));
				    elemTempRelPart2.setAttribute("idRef", ""+(String)slId.get(i));
				}
			}
		} else if(hmTempMap.get("to[PLMFst_FlexibleFastenerInstance].from.physicalid") != null && hmTempMap.get("to[PLMFst_FlexibleFastenerInstance].from.physicalid") instanceof StringList) {
			slId = (StringList)hmTempMap.get("to[PLMFst_FlexibleFastenerInstance].from.physicalid");
			slName = (StringList)hmTempMap.get("to[PLMFst_FlexibleFastenerInstance].from.name");
			slLen = slId.size();
			for(int i=0;i<slLen;i++) {
				if(hmParent!=null && !hmParent.isEmpty() && hmParent.containsKey((String)slId.get(i))) {
					dobj = DomainObject.newInstance(context, (String)slId.get(i));
					elemTempRelPart2.setAttribute(KEY_REF, "MechanicalComponent."+(String)hmParent.get((String)slId.get(i)));
				    elemTempRelPart2.setAttribute("idRef", ""+(String)slId.get(i));
				}
			}
		}
		else {
			if (UIUtil.isNotNullAndNotEmpty((String)hmTempMap.get("to[VPMRepInstance].from.physicalid"))) {
		        elemTempRelPart2.setAttribute(KEY_REF, "MechanicalComponent."+(String)hmTempMap.get("to[VPMRepInstance].from.name"));
		        elemTempRelPart2.setAttribute("idRef", ""+(String)hmTempMap.get("to[VPMRepInstance].from.physicalid"));
		    } else if (UIUtil.isNotNullAndNotEmpty((String)hmTempMap.get("to[VPMInstance].from.physicalid"))) {
		        elemTempRelPart2.setAttribute(KEY_REF, "MechanicalComponent."+(String)hmTempMap.get("to[VPMInstance].from.name"));
		        elemTempRelPart2.setAttribute("idRef", ""+(String)hmTempMap.get("to[VPMInstance].from.physicalid"));
		    } else if (UIUtil.isNotNullAndNotEmpty((String)hmTempMap.get("to[BundleFastenerInstance].from.physicalid"))) {
		        elemTempRelPart2.setAttribute(KEY_REF, "MechanicalComponent."+(String)hmTempMap.get("to[BundleFastenerInstance].from.name"));
		        elemTempRelPart2.setAttribute("idRef", ""+(String)hmTempMap.get("to[BundleFastenerInstance].from.physicalid"));
		    } else if (UIUtil.isNotNullAndNotEmpty((String)hmTempMap.get("to[PLMFst_FlexibleFastenerInstance].from.physicalid"))) {
		        elemTempRelPart2.setAttribute(KEY_REF, "MechanicalComponent."+(String)hmTempMap.get("to[PLMFst_FlexibleFastenerInstance].from.name"));
		        elemTempRelPart2.setAttribute("idRef", ""+(String)hmTempMap.get("to[PLMFst_FlexibleFastenerInstance].from.physicalid"));
		    }
		}
		
		
		boolean isKeyMissingOrEmpty = !elemTempRelPart2.hasAttribute(KEY_REF) || !elemTempRelPart2.hasAttribute("idRef");
		
		if(!isKeyMissingOrEmpty) {
			elemTempRelPart.appendChild(elemTempRelPart2);
		}
		
		elemRelTemp.appendChild(elemTempRelPart);
		
	}catch(Exception e) {
		e.printStackTrace();
	}
	
}



private void appendMechanicalComponentPackage(Context context, Document doc, Map hmTempMap, Element elemTemp,
		String strFilePath, String strName) throws Exception{
	try {
		Element elemTempPart = doc.createElement("MechanicalComponent");
		elemTempPart.setAttribute(KEY, "MechanicalComponent."+(String)hmTempMap.get(NAME));
		Element elemTempPart1 = doc.createElement(DC_IDENTIFIER);
		elemTempPart1.setTextContent((String)hmTempMap.get(KEY_PHYSICALID));
		elemTempPart.appendChild(elemTempPart1);
		
		Element elemTempPart2 = doc.createElement(NUMBER);
		elemTempPart.appendChild(elemTempPart2);
		
		Element elemTempPart3 = doc.createElement(DC_TITLE);
		elemTempPart3.setTextContent((String)hmTempMap.get(NAME));
		elemTempPart.appendChild(elemTempPart3);
		
		Element elemTempPart4 = doc.createElement(TYPE);
		elemTempPart4.setTextContent((String)hmTempMap.get(TYPE));
		elemTempPart.appendChild(elemTempPart4);
		
		Element elemTempPart5 = doc.createElement(DATE_TIME);
		
		 // getting the system date
        Date date = new Date((String)hmTempMap.get(ORIGINATED));
          
        // getting the object of the Timestamp class
        Timestamp ts = new Timestamp(date.getTime());
        
        SimpleDateFormat formatter  = new SimpleDateFormat(YYYY_MM_DD_T_HH_MM_SS_Z);
        
		elemTempPart5.setTextContent(formatter.format(ts));
		elemTempPart.appendChild(elemTempPart5);
		
		appendMachanicalComponentPartsAttributes6To12(doc,hmTempMap,elemTempPart);
		appendMachanicalComponentPartsAttributes13To26(doc,hmTempMap,elemTempPart);
		appendMachanicalComponentPartsAttributes27To39(doc,hmTempMap,elemTempPart);
		appendMachanicalComponentPartsAttributes40To52(doc,hmTempMap,elemTempPart);
		appendMachanicalComponentPartsAttributes53To62(doc,hmTempMap,elemTempPart);
		
		elemTemp.appendChild(elemTempPart);
	}catch(Exception e) {
		e.printStackTrace();
	}
	
}

private void appendMachanicalComponentPartsAttributes53To62(Document doc, Map hmTempMap,Element elemTempPart) throws Exception {
	Element elemTempPart53 = doc.createElement("dic:customAttribute");
	elemTempPart53.setAttribute(NAME, "VPMReference_STDPART_NOMENCLATURE");
	elemTempPart53.setAttribute(TYPE, "string");
	elemTempPart53.setTextContent(UIUtil.isNullOrEmpty((String)hmTempMap.get("attribute[BOE_VPMReferenceExt_STDPART01.BOE_STDPART_NOMENCLATURE]"))?"":(String)hmTempMap.get("attribute[BOE_VPMReferenceExt_STDPART01.BOE_STDPART_NOMENCLATURE]"));
	elemTempPart.appendChild(elemTempPart53);
	
	Element elemTempPart54 = doc.createElement("dic:customAttribute");
	elemTempPart54.setAttribute(NAME, "VPMReference_STDPART_OUTSIDE_DIAMETER");
	elemTempPart54.setAttribute(TYPE, "double");
	elemTempPart54.setTextContent(UIUtil.isNullOrEmpty((String)hmTempMap.get("attribute[BOE_VPMReferenceExt_STDPART01.BOE_STDPART_OUTSIDE_DIAMETER]"))?"":(String)hmTempMap.get("attribute[BOE_VPMReferenceExt_STDPART01.BOE_STDPART_OUTSIDE_DIAMETER]"));
	elemTempPart.appendChild(elemTempPart54);
	
	Element elemTempPart55 = doc.createElement("dic:customAttribute");
	elemTempPart55.setAttribute(NAME, "VPMReference_STDPART_STANDARD_NUMBER");
	elemTempPart55.setAttribute(TYPE, "string");
	elemTempPart55.setTextContent(UIUtil.isNullOrEmpty((String)hmTempMap.get("attribute[BOE_VPMReferenceExt_STDPART01.BOE_STDPART_STANDARD_NUMBER]"))?"":(String)hmTempMap.get("attribute[BOE_VPMReferenceExt_STDPART01.BOE_STDPART_STANDARD_NUMBER]"));
	elemTempPart.appendChild(elemTempPart55);
	
	Element elemTempPart56 = doc.createElement("dic:customAttribute");
	elemTempPart56.setAttribute(NAME, "VPMReference_STDPART_THICKNESS");
	elemTempPart56.setAttribute(TYPE, "double");
	elemTempPart56.setTextContent(UIUtil.isNullOrEmpty((String)hmTempMap.get("attribute[BOE_VPMReferenceExt_STDPART01.BOE_STDPART_THICKNESS]"))?"":(String)hmTempMap.get("attribute[BOE_VPMReferenceExt_STDPART01.BOE_STDPART_THICKNESS]"));
	elemTempPart.appendChild(elemTempPart56);
	
	Element elemTempPart57 = doc.createElement("dic:customAttribute");
	elemTempPart57.setAttribute(NAME, "VPMReference_STDPART_THREAD_CLASS");
	elemTempPart57.setAttribute(TYPE, "string");
	elemTempPart57.setTextContent(UIUtil.isNullOrEmpty((String)hmTempMap.get("attribute[BOE_VPMReferenceExt_STDPART01.BOE_STDPART_THREAD_CLASS]"))?"":(String)hmTempMap.get("attribute[BOE_VPMReferenceExt_STDPART01.BOE_STDPART_THREAD_CLASS]"));
	elemTempPart.appendChild(elemTempPart57);
	
	Element elemTempPart58 = doc.createElement("dic:customAttribute");
	elemTempPart58.setAttribute(NAME, "VPMReference_STDSHAREDSUPPORT_MATERIAL_NAME");
	elemTempPart58.setAttribute(TYPE, "string");
	elemTempPart58.setTextContent(UIUtil.isNullOrEmpty((String)hmTempMap.get("attribute[BOE_VPMReferenceExt_STDSHAREDSUPPORT01.BOE_STDSHAREDSUPPORT_MATERIAL_NAME]"))?"":(String)hmTempMap.get("attribute[BOE_VPMReferenceExt_STDSHAREDSUPPORT01.BOE_STDSHAREDSUPPORT_MATERIAL_NAME]"));
	elemTempPart.appendChild(elemTempPart58);
	
	Element elemTempPart59 = doc.createElement("dic:customAttribute");
	elemTempPart59.setAttribute(NAME, "VPMReference_STDSHAREDSUPPORT_NOMINAL_SIZE");
	elemTempPart59.setAttribute(TYPE, "string");
	elemTempPart59.setTextContent(UIUtil.isNullOrEmpty((String)hmTempMap.get("attribute[BOE_VPMReferenceExt_STDSHAREDSUPPORT01.BOE_STDSHAREDSUPPORT_NOMINAL_SIZE]"))?"":(String)hmTempMap.get("attribute[BOE_VPMReferenceExt_STDSHAREDSUPPORT01.BOE_STDSHAREDSUPPORT_NOMINAL_SIZE]"));
	elemTempPart.appendChild(elemTempPart59);
	
	Element elemTempPart60 = doc.createElement("dic:customAttribute");
	elemTempPart60.setAttribute(NAME, "IP_Copyright");
	elemTempPart60.setAttribute(TYPE, "string");
	elemTempPart60.setTextContent(BOEING_PROPRIETARY);
	elemTempPart.appendChild(elemTempPart60);
	
	Element elemTempPart61 = doc.createElement("dic:customAttribute");
	elemTempPart61.setAttribute(NAME, "IP_License");
	elemTempPart61.setAttribute(TYPE, "string");
	elemTempPart61.setTextContent(JAXA);
	elemTempPart.appendChild(elemTempPart61);
	
	Element elemTempPart62 = doc.createElement("dic:customAttribute");
	elemTempPart62.setAttribute(NAME, "Exchanged Status_RepoPrivilege");
	elemTempPart62.setAttribute(TYPE, "string");
	elemTempPart62.setTextContent(UIUtil.isNullOrEmpty((String)hmTempMap.get("attribute[RepoPrivilege]"))?"":(String)hmTempMap.get("attribute[RepoPrivilege]"));
	elemTempPart.appendChild(elemTempPart62);
}

private void appendMachanicalComponentPartsAttributes40To52(Document doc, Map hmTempMap,Element elemTempPart) throws Exception {
	Element elemTempPart40 = doc.createElement("dic:customAttribute");
	elemTempPart40.setAttribute(NAME, "VPMReference_STDMAT_VOLUME");
	elemTempPart40.setAttribute(TYPE, "double");
	elemTempPart40.setTextContent(UIUtil.isNullOrEmpty((String)hmTempMap.get("attribute[BOE_VPMReferenceExt_STDMAT02.BOE_STDMAT_VOLUME]"))?"":(String)hmTempMap.get("attribute[BOE_VPMReferenceExt_STDMAT02.BOE_STDMAT_VOLUME]"));
	elemTempPart.appendChild(elemTempPart40);
	
	Element elemTempPart41 = doc.createElement("dic:customAttribute");
	elemTempPart41.setAttribute(NAME, "VPMReference_STDMAT_WALL_THICKNESS");
	elemTempPart41.setAttribute(TYPE, "double");
	elemTempPart41.setTextContent(UIUtil.isNullOrEmpty((String)hmTempMap.get("attribute[BOE_VPMReferenceExt_STDMAT02.BOE_STDMAT_WALL_THICKNESS]"))?"":(String)hmTempMap.get("attribute[BOE_VPMReferenceExt_STDMAT02.BOE_STDMAT_WALL_THICKNESS]"));
	elemTempPart.appendChild(elemTempPart41);
	
	Element elemTempPart42 = doc.createElement("dic:customAttribute");
	elemTempPart42.setAttribute(NAME, "VPMReference_STDMAT_WEIGHT");
	elemTempPart42.setAttribute(TYPE, "double");
	elemTempPart42.setTextContent(UIUtil.isNullOrEmpty((String)hmTempMap.get("attribute[BOE_VPMReferenceExt_STDMAT02.BOE_STDMAT_WEIGHT]"))?"":(String)hmTempMap.get("attribute[BOE_VPMReferenceExt_STDMAT02.BOE_STDMAT_WEIGHT]"));
	elemTempPart.appendChild(elemTempPart42);
	
	Element elemTempPart43 = doc.createElement("dic:customAttribute");
	elemTempPart43.setAttribute(NAME, "VPMReference_STDMAT_WIDTH");
	elemTempPart43.setAttribute(TYPE, "double");
	elemTempPart43.setTextContent(UIUtil.isNullOrEmpty((String)hmTempMap.get("attribute[BOE_VPMReferenceExt_STDMAT02.BOE_STDMAT_WIDTH]"))?"":(String)hmTempMap.get("attribute[BOE_VPMReferenceExt_STDMAT02.BOE_STDMAT_WIDTH]"));
	elemTempPart.appendChild(elemTempPart43);
	
	Element elemTempPart44 = doc.createElement("dic:customAttribute");
	elemTempPart44.setAttribute(NAME, "VPMReference_STDMAT_FIND_NO");
	elemTempPart44.setAttribute(TYPE, "string");
	elemTempPart44.setTextContent(UIUtil.isNullOrEmpty((String)hmTempMap.get("attribute[BOE_VPMReferenceExt_STDMAT02.BOE_STDMAT_FIND_NO]"))?"":(String)hmTempMap.get("attribute[BOE_VPMReferenceExt_STDMAT02.BOE_STDMAT_FIND_NO]"));
	elemTempPart.appendChild(elemTempPart44);
	
	Element elemTempPart45 = doc.createElement("dic:customAttribute");
	elemTempPart45.setAttribute(NAME, "VPMReference_STDPART_ANGLE");
	elemTempPart45.setAttribute(TYPE, "double");
	elemTempPart45.setTextContent(UIUtil.isNullOrEmpty((String)hmTempMap.get("attribute[BOE_VPMReferenceExt_STDPART01.BOE_STDPART_ANGLE]"))?"":(String)hmTempMap.get("attribute[BOE_VPMReferenceExt_STDPART01.BOE_STDPART_ANGLE]"));
	elemTempPart.appendChild(elemTempPart45);
	
	Element elemTempPart46 = doc.createElement("dic:customAttribute");
	elemTempPart46.setAttribute(NAME, "VPMReference_STDPART_DIAMETER");
	elemTempPart46.setAttribute(TYPE, "double");
	elemTempPart46.setTextContent(UIUtil.isNullOrEmpty((String)hmTempMap.get("attribute[BOE_VPMReferenceExt_STDPART01.BOE_STDPART_DIAMETER]"))?"":(String)hmTempMap.get("attribute[BOE_VPMReferenceExt_STDPART01.BOE_STDPART_DIAMETER]"));
	elemTempPart.appendChild(elemTempPart46);
	
	Element elemTempPart47 = doc.createElement("dic:customAttribute");
	elemTempPart47.setAttribute(NAME, "VPMReference_STDPART_FINISH");
	elemTempPart47.setAttribute(TYPE, "string");
	elemTempPart47.setTextContent(UIUtil.isNullOrEmpty((String)hmTempMap.get("attribute[BOE_VPMReferenceExt_STDPART01.BOE_STDPART_FINISH]"))?"":(String)hmTempMap.get("attribute[BOE_VPMReferenceExt_STDPART01.BOE_STDPART_FINISH]"));
	elemTempPart.appendChild(elemTempPart47);
	
	Element elemTempPart48 = doc.createElement("dic:customAttribute");
	elemTempPart48.setAttribute(NAME, "VPMReference_STDPART_GRIP_LENGTH");
	elemTempPart48.setAttribute(TYPE, "double");
	elemTempPart48.setTextContent(UIUtil.isNullOrEmpty((String)hmTempMap.get("attribute[BOE_VPMReferenceExt_STDPART01.BOE_STDPART_GRIP_LENGTH]"))?"":(String)hmTempMap.get("attribute[BOE_VPMReferenceExt_STDPART01.BOE_STDPART_GRIP_LENGTH]"));
	elemTempPart.appendChild(elemTempPart48);
	
	Element elemTempPart49 = doc.createElement("dic:customAttribute");
	elemTempPart49.setAttribute(NAME, "VPMReference_STDPART_HEAD_TYPE");
	elemTempPart49.setAttribute(TYPE, "string");
	elemTempPart49.setTextContent(UIUtil.isNullOrEmpty((String)hmTempMap.get("attribute[BOE_VPMReferenceExt_STDPART01.BOE_STDPART_HEAD_TYPE]"))?"":(String)hmTempMap.get("attribute[BOE_VPMReferenceExt_STDPART01.BOE_STDPART_HEAD_TYPE]"));
	elemTempPart.appendChild(elemTempPart49);
	
	Element elemTempPart50 = doc.createElement("dic:customAttribute");
	elemTempPart50.setAttribute(NAME, "VPMReference_STDPART_INSIDE_DIAMETER");
	elemTempPart50.setAttribute(TYPE, "double");
	elemTempPart50.setTextContent(UIUtil.isNullOrEmpty((String)hmTempMap.get("attribute[BOE_VPMReferenceExt_STDPART01.BOE_STDPART_INSIDE_DIAMETER]"))?"":(String)hmTempMap.get("attribute[BOE_VPMReferenceExt_STDPART01.BOE_STDPART_INSIDE_DIAMETER]"));
	elemTempPart.appendChild(elemTempPart50);
	
	Element elemTempPart51 = doc.createElement("dic:customAttribute");
	elemTempPart51.setAttribute(NAME, "VPMReference_STDPART_LENGTH");
	elemTempPart51.setAttribute(TYPE, "double");
	elemTempPart51.setTextContent(UIUtil.isNullOrEmpty((String)hmTempMap.get("attribute[BOE_VPMReferenceExt_STDPART01.BOE_STDPART_LENGTH]"))?"":(String)hmTempMap.get("attribute[BOE_VPMReferenceExt_STDPART01.BOE_STDPART_LENGTH]"));
	elemTempPart.appendChild(elemTempPart51);
	
	Element elemTempPart52 = doc.createElement("dic:customAttribute");
	elemTempPart52.setAttribute(NAME, "VPMReference_STDPART_MATERIAL");
	elemTempPart52.setAttribute(TYPE, "string");
	elemTempPart52.setTextContent(UIUtil.isNullOrEmpty((String)hmTempMap.get("attribute[BOE_VPMReferenceExt_STDPART01.BOE_STDPART_MATERIAL]"))?"":(String)hmTempMap.get("attribute[BOE_VPMReferenceExt_STDPART01.BOE_STDPART_MATERIAL]"));
	elemTempPart.appendChild(elemTempPart52);

}

private void appendMachanicalComponentPartsAttributes27To39(Document doc, Map hmTempMap,Element elemTempPart) throws Exception {
	Element elemTempPart27 = doc.createElement("dic:customAttribute");
	elemTempPart27.setAttribute(NAME, "VPMReference_STDMAT_EXTRUSION_NUMBER");
	elemTempPart27.setAttribute(TYPE, "string");
	elemTempPart27.setTextContent(UIUtil.isNullOrEmpty((String)hmTempMap.get("attribute[BOE_VPMReferenceExt_STDMAT02.BOE_STDMAT_EXTRUSION_NUMBER]"))?"":(String)hmTempMap.get("attribute[BOE_VPMReferenceExt_STDMAT02.BOE_STDMAT_EXTRUSION_NUMBER]"));
	elemTempPart.appendChild(elemTempPart27);
	
	Element elemTempPart29 = doc.createElement("dic:customAttribute");
	elemTempPart29.setAttribute(NAME, "VPMReference_STDMAT_ID");
	elemTempPart29.setAttribute(TYPE, "string");
	elemTempPart29.setTextContent(UIUtil.isNullOrEmpty((String)hmTempMap.get("attribute[BOE_VPMReferenceExt_STDMAT02.BOE_STDMAT_ID]"))?"":(String)hmTempMap.get("attribute[BOE_VPMReferenceExt_STDMAT02.BOE_STDMAT_ID]"));
	elemTempPart.appendChild(elemTempPart29);
	
	Element elemTempPart30 = doc.createElement("dic:customAttribute");
	elemTempPart30.setAttribute(NAME, "VPMReference_STDMAT_IN_DIAMETER");
	elemTempPart30.setAttribute(TYPE, "double");
	elemTempPart30.setTextContent(UIUtil.isNullOrEmpty((String)hmTempMap.get("attribute[BOE_VPMReferenceExt_STDMAT02.BOE_STDMAT_IN_DIAMETER]"))?"":(String)hmTempMap.get("attribute[BOE_VPMReferenceExt_STDMAT02.BOE_STDMAT_IN_DIAMETER]"));
	elemTempPart.appendChild(elemTempPart30);
	
	Element elemTempPart31 = doc.createElement("dic:customAttribute");
	elemTempPart31.setAttribute(NAME, "VPMReference_STDMAT_LENGTH");
	elemTempPart31.setAttribute(TYPE, "double");
	elemTempPart31.setTextContent(UIUtil.isNullOrEmpty((String)hmTempMap.get("attribute[BOE_VPMReferenceExt_STDMAT02.BOE_STDMAT_LENGTH]"))?"":(String)hmTempMap.get("attribute[BOE_VPMReferenceExt_STDMAT02.BOE_STDMAT_LENGTH]"));
	elemTempPart.appendChild(elemTempPart31);
	
	Element elemTempPart32 = doc.createElement("dic:customAttribute");
	elemTempPart32.setAttribute(NAME, "VPMReference_STDMAT_LONG_TRANSVERSE");
	elemTempPart32.setAttribute(TYPE, "double");
	elemTempPart32.setTextContent(UIUtil.isNullOrEmpty((String)hmTempMap.get("attribute[BOE_VPMReferenceExt_STDMAT02.BOE_STDMAT_LONG_TRANSVERSE]"))?"":(String)hmTempMap.get("attribute[BOE_VPMReferenceExt_STDMAT02.BOE_STDMAT_LONG_TRANSVERSE]"));
	elemTempPart.appendChild(elemTempPart32);
	
	Element elemTempPart33 = doc.createElement("dic:customAttribute");
	elemTempPart33.setAttribute(NAME, "VPMReference_STDMAT_LONGITUDINAL");
	elemTempPart33.setAttribute(TYPE, "double");
	elemTempPart33.setTextContent(UIUtil.isNullOrEmpty((String)hmTempMap.get("attribute[BOE_VPMReferenceExt_STDMAT02.BOE_STDMAT_LONGITUDINAL]"))?"":(String)hmTempMap.get("attribute[BOE_VPMReferenceExt_STDMAT02.BOE_STDMAT_LONGITUDINAL]"));
	elemTempPart.appendChild(elemTempPart33);
	
	Element elemTempPart34 = doc.createElement("dic:customAttribute");
	elemTempPart34.setAttribute(NAME, "VPMReference_STDMAT_OUT_DIAMETER");
	elemTempPart34.setAttribute(TYPE, "double");
	elemTempPart34.setTextContent(UIUtil.isNullOrEmpty((String)hmTempMap.get("attribute[BOE_VPMReferenceExt_STDMAT02.BOE_STDMAT_OUT_DIAMETER]"))?"":(String)hmTempMap.get("attribute[BOE_VPMReferenceExt_STDMAT02.BOE_STDMAT_OUT_DIAMETER]"));
	elemTempPart.appendChild(elemTempPart34);
	
	Element elemTempPart35 = doc.createElement("dic:customAttribute");
	elemTempPart35.setAttribute(NAME, "VPMReference_STDMAT_PREFERRED_ALTERNATE");
	elemTempPart35.setAttribute(TYPE, "string");
	elemTempPart35.setTextContent(UIUtil.isNullOrEmpty((String)hmTempMap.get("attribute[BOE_VPMReferenceExt_STDMAT02.BOE_STDMAT_PREFERRED_ALTERNATE]"))?"":(String)hmTempMap.get("attribute[BOE_VPMReferenceExt_STDMAT02.BOE_STDMAT_PREFERRED_ALTERNATE]"));
	elemTempPart.appendChild(elemTempPart35);
	
	Element elemTempPart36 = doc.createElement("dic:customAttribute");
	elemTempPart36.setAttribute(NAME, "VPMReference_STDMAT_QTY");
	elemTempPart36.setAttribute(TYPE, "integer");
	elemTempPart36.setTextContent(UIUtil.isNullOrEmpty((String)hmTempMap.get("attribute[BOE_VPMReferenceExt_STDMAT02.BOE_STDMAT_QTY]"))?"":(String)hmTempMap.get("attribute[BOE_VPMReferenceExt_STDMAT02.BOE_STDMAT_QTY]"));
	elemTempPart.appendChild(elemTempPart36);
	
	Element elemTempPart37 = doc.createElement("dic:customAttribute");
	elemTempPart37.setAttribute(NAME, "VPMReference_STDMAT_SHORT_TRANSVERSE");
	elemTempPart37.setAttribute(TYPE, "double");
	elemTempPart37.setTextContent(UIUtil.isNullOrEmpty((String)hmTempMap.get("attribute[BOE_VPMReferenceExt_STDMAT02.BOE_STDMAT_SHORT_TRANSVERSE]"))?"":(String)hmTempMap.get("attribute[BOE_VPMReferenceExt_STDMAT02.BOE_STDMAT_SHORT_TRANSVERSE]"));
	elemTempPart.appendChild(elemTempPart37);
	
	Element elemTempPart38 = doc.createElement("dic:customAttribute");
	elemTempPart38.setAttribute(NAME, "VPMReference_STDMAT_THICKNESS");
	elemTempPart38.setAttribute(TYPE, "double");
	elemTempPart38.setTextContent(UIUtil.isNullOrEmpty((String)hmTempMap.get("attribute[BOE_VPMReferenceExt_STDMAT02.BOE_STDMAT_THICKNESS]"))?"":(String)hmTempMap.get("attribute[BOE_VPMReferenceExt_STDMAT02.BOE_STDMAT_THICKNESS]"));
	elemTempPart.appendChild(elemTempPart38);
	
	Element elemTempPart39 = doc.createElement("dic:customAttribute");
	elemTempPart39.setAttribute(NAME, "VPMReference_STDMAT_UOM");
	elemTempPart39.setAttribute(TYPE, "string");
	elemTempPart39.setTextContent(UIUtil.isNullOrEmpty((String)hmTempMap.get("attribute[BOE_VPMReferenceExt_STDMAT02.BOE_STDMAT_UOM]"))?"":(String)hmTempMap.get("attribute[BOE_VPMReferenceExt_STDMAT02.BOE_STDMAT_UOM]"));
	elemTempPart.appendChild(elemTempPart39);
	
}

private void appendMachanicalComponentPartsAttributes13To26(Document doc, Map hmTempMap,Element elemTempPart) throws Exception {
	Element elemTempPart13 = doc.createElement("dic:customAttribute");
	elemTempPart13.setAttribute(NAME, "VPMReference_DetailType");
	elemTempPart13.setAttribute(TYPE, "string");
	elemTempPart13.setTextContent(UIUtil.isNullOrEmpty((String)hmTempMap.get("attribute[BOE_VPMReferenceExt_Detail_STRUCT_01.BOE_DetailType]"))?"":(String)hmTempMap.get("attribute[BOE_VPMReferenceExt_Detail_STRUCT_01.BOE_DetailType]"));
	elemTempPart.appendChild(elemTempPart13);
	
	Element elemTempPart14 = doc.createElement("dic:customAttribute");
	elemTempPart14.setAttribute(NAME, "VPMReference_LotControlled");
	elemTempPart14.setAttribute(TYPE, "boolean");
	elemTempPart14.setTextContent(UIUtil.isNullOrEmpty((String)hmTempMap.get("attribute[BOE_VPMReferenceExt_Detail_STRUCT_01.BOE_LotControlled]"))?"":(String)hmTempMap.get("attribute[BOE_VPMReferenceExt_Detail_STRUCT_01.BOE_LotControlled]"));
	elemTempPart.appendChild(elemTempPart14);
	
	Element elemTempPart15 = doc.createElement("dic:customAttribute");
	elemTempPart15.setAttribute(NAME, "VPMReference_SerialNumberControlled");
	elemTempPart15.setAttribute(TYPE, "boolean");
	elemTempPart15.setTextContent(UIUtil.isNullOrEmpty((String)hmTempMap.get("attribute[BOE_VPMReferenceExt_Detail_STRUCT_01.BOE_SerialNumberControlled]"))?"":(String)hmTempMap.get("attribute[BOE_VPMReferenceExt_Detail_STRUCT_01.BOE_SerialNumberControlled]"));
	elemTempPart.appendChild(elemTempPart15);
	
	Element elemTempPart16 = doc.createElement("dic:customAttribute");
	elemTempPart16.setAttribute(NAME, "VPMReference_UniqueIdentifier");
	elemTempPart16.setAttribute(TYPE, "boolean");
	elemTempPart16.setTextContent(UIUtil.isNullOrEmpty((String)hmTempMap.get("attribute[BOE_VPMReferenceExt_Detail_STRUCT_01.BOE_UniqueIdentifier]"))?"":(String)hmTempMap.get("attribute[BOE_VPMReferenceExt_Detail_STRUCT_01.BOE_UniqueIdentifier]"));
	elemTempPart.appendChild(elemTempPart16);
	
	Element elemTempPart17 = doc.createElement("dic:customAttribute");
	elemTempPart17.setAttribute(NAME, "Installation_InstallationType");
	elemTempPart17.setAttribute(TYPE, "string");
	elemTempPart17.setTextContent(UIUtil.isNullOrEmpty((String)hmTempMap.get("attribute[BOE_InstallationExt_PDD_01.BOE_InstallationType]"))?"":(String)hmTempMap.get("attribute[BOE_InstallationExt_PDD_01.BOE_InstallationType]"));
	elemTempPart.appendChild(elemTempPart17);
	
	Element elemTempPart18 = doc.createElement("dic:customAttribute");
	elemTempPart18.setAttribute(NAME, "Installation_IntendedUse");
	elemTempPart18.setAttribute(TYPE, "string");
	elemTempPart18.setTextContent(UIUtil.isNullOrEmpty((String)hmTempMap.get("attribute[BOE_InstallationExt_PDD_01.BOE_IntendedUse]"))?"":(String)hmTempMap.get("attribute[BOE_InstallationExt_PDD_01.BOE_IntendedUse]"));
	elemTempPart.appendChild(elemTempPart18);
	
	Element elemTempPart19 = doc.createElement("dic:customAttribute");
	elemTempPart19.setAttribute(NAME, "Installation_MetallicMachinedComplexityCode");
	elemTempPart19.setAttribute(TYPE, "string");
	elemTempPart19.setTextContent(UIUtil.isNullOrEmpty((String)hmTempMap.get("attribute[BOE_VPMReferenceExt_MetallicMachined_DM1_PDD_01.BOE_PD_MetallicMachinedComplexityCode]"))?"":(String)hmTempMap.get("attribute[BOE_VPMReferenceExt_MetallicMachined_DM1_PDD_01.BOE_PD_MetallicMachinedComplexityCode]"));
	elemTempPart.appendChild(elemTempPart19);
	
	Element elemTempPart20 = doc.createElement("dic:customAttribute");
	elemTempPart20.setAttribute(NAME, "Installation_MetallicMachinedSizeCode");
	elemTempPart20.setAttribute(TYPE, "string");
	elemTempPart20.setTextContent(UIUtil.isNullOrEmpty((String)hmTempMap.get("attribute[BOE_VPMReferenceExt_MetallicMachined_DM1_PDD_01.BOE_PD_MetallicMachinedSizeCode]"))?"":(String)hmTempMap.get("attribute[BOE_VPMReferenceExt_MetallicMachined_DM1_PDD_01.BOE_PD_MetallicMachinedSizeCode]"));
	elemTempPart.appendChild(elemTempPart20);
	
	Element elemTempPart21 = doc.createElement("dic:customAttribute");
	elemTempPart21.setAttribute(NAME, "Installation_MetallicMachinedMfgCode");
	elemTempPart21.setAttribute(TYPE, "string");
	elemTempPart21.setTextContent(UIUtil.isNullOrEmpty((String)hmTempMap.get("attribute[BOE_VPMReferenceExt_MetallicMachined_DM1_PDD_01.BOE_PD_MetallicMachinedMfgCode]"))?"":(String)hmTempMap.get("attribute[BOE_VPMReferenceExt_MetallicMachined_DM1_PDD_01.BOE_PD_MetallicMachinedMfgCode]"));
	elemTempPart.appendChild(elemTempPart21);
	
	Element elemTempPart22 = doc.createElement("dic:customAttribute");
	elemTempPart22.setAttribute(NAME, "Requirement_WBS Number");
	elemTempPart22.setAttribute(TYPE, "string");
	elemTempPart22.setTextContent(EMPTY);
	elemTempPart.appendChild(elemTempPart22);
	
	Element elemTempPart23 = doc.createElement("dic:customAttribute");
	elemTempPart23.setAttribute(NAME, "Assembly_IntendedUse");
	elemTempPart23.setAttribute(TYPE, "string");
	elemTempPart23.setTextContent(UIUtil.isNullOrEmpty((String)hmTempMap.get("attribute[BOE_VPMReferenceExt_Detail_STRUCT_01.BOE_IntendedUse]"))?"":(String)hmTempMap.get("attribute[BOE_VPMReferenceExt_Detail_STRUCT_01.BOE_IntendedUse]"));
	elemTempPart.appendChild(elemTempPart23);
	
	Element elemTempPart24 = doc.createElement("dic:customAttribute");
	elemTempPart24.setAttribute(NAME, "VPMReference_STDMAT_ACROSS_FLATS_DIM");
	elemTempPart24.setAttribute(TYPE, "double");
	elemTempPart24.setTextContent(UIUtil.isNullOrEmpty((String)hmTempMap.get("attribute[BOE_VPMReferenceExt_STDMAT02.BOE_STDMAT_ACROSS_FLATS_DIM]"))?"":(String)hmTempMap.get("attribute[BOE_VPMReferenceExt_STDMAT02.BOE_STDMAT_ACROSS_FLATS_DIM]"));
	elemTempPart.appendChild(elemTempPart24);
	
	Element elemTempPart25 = doc.createElement("dic:customAttribute");
	elemTempPart25.setAttribute(NAME, "VPMReference_STDMAT_ADD_DESCR");
	elemTempPart25.setAttribute(TYPE, "string");
	elemTempPart25.setTextContent(UIUtil.isNullOrEmpty((String)hmTempMap.get("attribute[BOE_VPMReferenceExt_STDMAT02.BOE_STDMAT_ADD_DESCR]"))?"":(String)hmTempMap.get("attribute[BOE_VPMReferenceExt_STDMAT02.BOE_STDMAT_ADD_DESCR]"));
	elemTempPart.appendChild(elemTempPart25);
	
	Element elemTempPart26 = doc.createElement("dic:customAttribute");
	elemTempPart26.setAttribute(NAME, "VPMReference_STDMAT_AREA");
	elemTempPart26.setAttribute(TYPE, "double");
	elemTempPart26.setTextContent(UIUtil.isNullOrEmpty((String)hmTempMap.get("attribute[BOE_VPMReferenceExt_STDMAT02.BOE_STDMAT_AREA]"))?"":(String)hmTempMap.get("attribute[BOE_VPMReferenceExt_STDMAT02.BOE_STDMAT_AREA]"));
	elemTempPart.appendChild(elemTempPart26);
}


private void appendMachanicalComponentPartsAttributes6To12(Document doc, Map hmTempMap,Element elemTempPart) throws Exception {
	
	Element elemTempPart6 = doc.createElement(REVISION);
	elemTempPart6.setTextContent((String)hmTempMap.get(REVISION));
	elemTempPart.appendChild(elemTempPart6);
	
	Element elemTempPart7 = doc.createElement("dic:customAttribute");
	elemTempPart7.setAttribute(NAME, "VPMReference_WBSNumber");
	elemTempPart7.setAttribute(TYPE, "string");
	elemTempPart7.setTextContent(UIUtil.isNullOrEmpty((String)hmTempMap.get("attribute[BOE_VPMReferenceExt_02.BOE_WBSNumber]"))?"":(String)hmTempMap.get("attribute[BOE_VPMReferenceExt_02.BOE_WBSNumber]"));
	elemTempPart.appendChild(elemTempPart7);
	
	Element elemTempPart8 = doc.createElement("dic:customAttribute");
	elemTempPart8.setAttribute(NAME, "VPMReference_CAGECodeCurrent");
	elemTempPart8.setAttribute(TYPE, "string");
	elemTempPart8.setTextContent(UIUtil.isNullOrEmpty((String)hmTempMap.get("attribute[BOE_VPMReferenceExt_01.BOE_CAGECodeCurrent]"))?"":(String)hmTempMap.get("attribute[BOE_VPMReferenceExt_01.BOE_CAGECodeCurrent]"));
	elemTempPart.appendChild(elemTempPart8);
	
	Element elemTempPart9 = doc.createElement("dic:customAttribute");
	elemTempPart9.setAttribute(NAME, "VPMReference_CAGECodeOriginal");
	elemTempPart9.setAttribute(TYPE, "string");
	elemTempPart9.setTextContent(UIUtil.isNullOrEmpty((String)hmTempMap.get("attribute[BOE_VPMReferenceExt_01.BOE_CAGECodeOriginal]"))?"":(String)hmTempMap.get("attribute[BOE_VPMReferenceExt_01.BOE_CAGECodeOriginal]"));
	elemTempPart.appendChild(elemTempPart9);
	
	Element elemTempPart10 = doc.createElement("dic:customAttribute");
	elemTempPart10.setAttribute(NAME, "VPMReference_ConfiguredVersion");
	elemTempPart10.setAttribute(TYPE, "string");
	elemTempPart10.setTextContent(UIUtil.isNullOrEmpty((String)hmTempMap.get("attribute[BOE_VPMReferenceExt_01.BOE_ConfiguredVersion]"))?"":(String)hmTempMap.get("attribute[BOE_VPMReferenceExt_01.BOE_ConfiguredVersion]"));
	elemTempPart.appendChild(elemTempPart10);
	
	Element elemTempPart11 = doc.createElement("dic:customAttribute");
	elemTempPart11.setAttribute(NAME, "VPMReference_DesignMaturityState");
	elemTempPart11.setAttribute(TYPE, "string");
	elemTempPart11.setTextContent(UIUtil.isNullOrEmpty((String)hmTempMap.get("attribute[BOE_VPMReferenceExt_01.BOE_DesignMaturityState]"))?"":(String)hmTempMap.get("attribute[BOE_VPMReferenceExt_01.BOE_DesignMaturityState]"));
	elemTempPart.appendChild(elemTempPart11);
	
	Element elemTempPart12 = doc.createElement("dic:customAttribute");
	elemTempPart12.setAttribute(NAME, "VPMReference_ReleaseDate");
	elemTempPart12.setAttribute(TYPE, "date");
	
	
	 // getting the system date
	Date date1 = null;
	Timestamp ts1 = null;
	SimpleDateFormat formatter1  = null;
	if(UIUtil.isNotNullAndNotEmpty((String)hmTempMap.get("attribute[BOE_VPMReferenceExt_01.BOE_ReleaseDate]"))) {
		date1 = new Date((String)hmTempMap.get("attribute[BOE_VPMReferenceExt_01.BOE_ReleaseDate]"));
		ts1 = new Timestamp(date1.getTime());
		formatter1  = new SimpleDateFormat(YYYY_MM_DD_T_HH_MM_SS_Z);
		elemTempPart12.setTextContent(UIUtil.isNullOrEmpty((String)hmTempMap.get("attribute[BOE_VPMReferenceExt_01.BOE_ReleaseDate]"))?"":formatter1.format(ts1));
	} else {
		elemTempPart12.setTextContent(EMPTY);
	}
	elemTempPart.appendChild(elemTempPart12);
	
}

public void appendPerson(Context context, Document doc, Map hmMap, Element elemTemp, String strFilePath,
		String strName) throws Exception {
	try {
		Element elemTempPerson = doc.createElement(PERSON);
		elemTempPerson.setAttribute(KEY, PERSON_DOT+(String)hmMap.get(SELECT_BOE_TDP_RECEIVERS_FULL_NAME));
		Element elemTempPerson1 = doc.createElement(DC_IDENTIFIER);
		elemTempPerson1.setTextContent((String)hmMap.get(SELECT_BOE_TDP_RECEIVERS_FULL_NAME));
		elemTempPerson.appendChild(elemTempPerson1);
		Element elemTempPerson2 = doc.createElement(NUMBER);
		elemTempPerson2.setTextContent((String)hmMap.get(SELECT_BOE_TDP_RECEIVERS_ORGANIZATION_NAME));
		elemTempPerson.appendChild(elemTempPerson2);
		Element elemTempPerson3 = doc.createElement(FIRSTNAME);
		elemTempPerson.appendChild(elemTempPerson3);
		
		Element elemTempPerson4 = doc.createElement(LASTNAME);
		elemTempPerson.appendChild(elemTempPerson4);
		
		Element elemTempPerson5 = doc.createElement(MAIL);
		elemTempPerson5.setTextContent((String)hmMap.get(SELECT_BOE_TDP_RECEIVERS_EMAIL_ADDRESS));
		elemTempPerson.appendChild(elemTempPerson5);
		
		Element elemTempPerson6 = doc.createElement(STREET);
		elemTempPerson.appendChild(elemTempPerson6);
		
		Element elemTempPerson7 = doc.createElement(ZIP_CODE);
		elemTempPerson.appendChild(elemTempPerson7);
		
		Element elemTempPerson8 = doc.createElement(CITY);
		elemTempPerson.appendChild(elemTempPerson8);
		
		Element elemTempPerson9 = doc.createElement(COUNTRY);
		elemTempPerson.appendChild(elemTempPerson9);
		
		elemTemp.appendChild(elemTempPerson);
		
	}catch (Exception e) {
		e.printStackTrace();
	}
	
}



public void addCadManifestXML(String strFilePath,Map hmMap,String strName,Element elemTemp8,Document doc) throws Exception{
	Document docF = null;
	Element rootElement = null;
	NodeList nodeList = null;
	Node node = null;
	try {
		//to[TDP_PackagePublication].from.name
        File xmlFile = new File(strFilePath+File.separator+"TempDirectory"+File.separator+"CADManifest_"+strName+XML_EXTENSION);
        DocumentBuilderFactory dbFactory = DocumentBuilderFactory.newInstance();
        DocumentBuilder dBuilder = dbFactory.newDocumentBuilder();
        docF = dBuilder.parse(xmlFile);
        rootElement = docF.getDocumentElement();
        
        nodeList = docF.getDocumentElement().getChildNodes();
        for (int i = 0; i < nodeList.getLength(); i++) {
            node = nodeList.item(i);
            if (node.getNodeType() == Node.ELEMENT_NODE) {
                rootElement.appendChild(node.cloneNode(true)); // Clone node before appending
            }
        }
        elemTemp8.appendChild(rootElement);
    } catch (Exception e) {
        e.printStackTrace();
    }
}

public void appendEnvelope(Context context,Document doc, Map hmMap, Element modelPart, String sFileNameTemp) throws Exception {
	try {
		Element elemTemp6 = doc.createElement(ENVELOPE);
        
        Element elemTemp7 = doc.createElement(DC_IDENTIFIER);
        elemTemp7.setTextContent(sFileNameTemp);
        elemTemp6.appendChild(elemTemp7);
        
        Element elemTemp8 = doc.createElement(DC_TITLE);
        elemTemp8.setTextContent((String)hmMap.get((String)hmMap.get(SELECT_ATTRIBUTE_TITLE)));
        elemTemp6.appendChild(elemTemp8);
        
        Element elemTemp9 = doc.createElement(DC_DESCRIPTION);
        elemTemp9.setTextContent((String)hmMap.get((String)hmMap.get(DESCRIPTION)));
        elemTemp6.appendChild(elemTemp9);
        
        // getting the system date
        Date date = new Date((String)hmMap.get(ORIGINATED));
          
        // getting the object of the Timestamp class
        Timestamp ts = new Timestamp(date.getTime());
        
        SimpleDateFormat formatter  = new SimpleDateFormat("yyyy-MM-dd'T'HHmmss'Z'");
        
        Element elemTemp10 = doc.createElement(DCTERMS_CREATED);
        elemTemp9.setTextContent((String)hmMap.get(formatter.format(ts)));
        elemTemp6.appendChild(elemTemp10);
        
        Element elemTemp11 = doc.createElement(ACKNOWLEDGE);
        elemTemp6.appendChild(elemTemp11);
        
        Element elemTemp12 = doc.createElement(SENDER);
        elemTemp12.setAttribute(KEY_REF, ORG_BOEING);
        elemTemp6.appendChild(elemTemp12);
        
        Element elemTemp13 = doc.createElement(RECIPIENT);
        elemTemp13.setAttribute(KEY_REF, ORG_PREFIX+(String)hmMap.get(TO_TDP_PACKAGE_PUBLICATION_FROM_ATTRIBUTE_BOE_TDP_RECEIVING_ORGANIZATION_NAME));
        elemTemp6.appendChild(elemTemp13);
        
        modelPart.appendChild(elemTemp6);
	}catch(Exception e) {
		e.printStackTrace();
	}
}

public void appendConversation(Context context,Document doc, Map hmMap, Element modelPart, String sFileNameTemp) throws Exception {
	try {
		Element elemTemp6 = doc.createElement(CONVERSATION);
        
        Element elemTemp7 = doc.createElement(DC_IDENTIFIER);
        elemTemp7.setTextContent(sFileNameTemp);
        elemTemp6.appendChild(elemTemp7);
        
        Element elemTemp8 = doc.createElement(DC_TITLE);
        elemTemp8.setTextContent((String)hmMap.get((String)hmMap.get(SELECT_ATTRIBUTE_TITLE)));
        elemTemp6.appendChild(elemTemp8);
        
        Element elemTemp9 = doc.createElement(DC_DESCRIPTION);
        elemTemp9.setTextContent((String)hmMap.get((String)hmMap.get(DESCRIPTION)));
        elemTemp6.appendChild(elemTemp9);
        
        modelPart.appendChild(elemTemp6);
	}catch(Exception e) {
		e.printStackTrace();
	}
}

public void appendSecurityClassification(Context context,Document doc, Map hmMap, Element modelPart, String sFileNameTemp) throws Exception {
	try {
		Element elemTemp = doc.createElement(SECURITY_CLASSIFICATION);
        modelPart.appendChild(elemTemp);
        
        Element elemTemp1 = doc.createElement(DC_DESCRIPTION);
        elemTemp1.setTextContent(STR_EXPORT_CONTROL);
        elemTemp.appendChild(elemTemp1);
        
        Element elemTemp2 = doc.createElement(DCTERMS_ACCESS_RIGHTS);
        elemTemp2.setTextContent("EAR99");
        elemTemp.appendChild(elemTemp2);
        
        Element elemTemp3 = doc.createElement(STR_COPYRIGHT);
        Element elemTemp4 = doc.createElement(OWNERS);
        Element elemTemp5 = doc.createElement(STR_OWNER);
        elemTemp5.setAttribute(KEY_REF, ORG_BOEING);
        elemTemp4.appendChild(elemTemp5);
        elemTemp3.appendChild(elemTemp4);
        
        Element elemTempRights = doc.createElement(DCTERMS_RIGHTS);
        elemTemp3.appendChild(elemTempRights);
        modelPart.appendChild(elemTemp3);
        
        appendEnvelope(context,doc, hmMap, modelPart, sFileNameTemp);
            
        Element elemTemp14 = doc.createElement(MESSAGE);
        Element elemTemp15 = doc.createElement(DEFINED_BY);
        elemTemp15.setAttribute(KEY_REF, PERSON_DOT+(String)PersonUtil.getFullName(context, (String)hmMap.get(OWNER)));
        elemTemp14.appendChild(elemTemp15);
        Element elemTemp16 = doc.createElement(APPROVAL);
        Element elemTemp17 = doc.createElement(APPROVED_BY);
        elemTemp17.setAttribute(KEY_REF, ORG_BOEING);
        elemTemp16.appendChild(elemTemp17);
        
        Element elemTemp18 = doc.createElement(DCTERMS_DATE_ACCEPTED);
        elemTemp16.appendChild(elemTemp18);
        elemTemp14.appendChild(elemTemp16);
        
        Element elemTemp19 = doc.createElement(PROCESS);
        elemTemp19.setAttribute(KEY_REF, "");
        elemTemp14.appendChild(elemTemp19);
        
        Element elemTemp20 = doc.createElement(STR_PROJECT);
        elemTemp20.setAttribute(KEY_REF, (String)hmMap.get(SELECT_BOE_TDP_PACKAGE_NAME));
        elemTemp14.appendChild(elemTemp20);
        
        Element elemTemp21 = doc.createElement(PRODUCT);
        elemTemp21.setAttribute(KEY_REF, "");
        elemTemp14.appendChild(elemTemp21);
        
        modelPart.appendChild(elemTemp14);
        
        appendConversation(context,doc, hmMap, modelPart, sFileNameTemp);
       
	} catch(Exception e) {
		e.printStackTrace();
	}
	
}

public String updateDDPImportStatus(Context context, String strId,String strStatus) throws Exception {
	DomainObject domDDPImportObj = null;
	JsonObjectBuilder jsonObject = Json.createObjectBuilder();
	String strName = null;
	try
    {
		ContextUtil.pushContext(context);
		domDDPImportObj = DomainObject.newInstance(context, strId);
		strName = (String)domDDPImportObj.getName(context);
		if(UIUtil.isNotNullAndNotEmpty(strStatus) && strStatus.equalsIgnoreCase(KEY_SUCCESS)) {
			domDDPImportObj.setAttributeValue(context, "BOE_DDPImportStatus", "ImportedSuccessfully");
		}
		else {
			domDDPImportObj.setAttributeValue(context, "BOE_DDPImportStatus", "3DXMLImportFailed");
			domDDPImportObj.setAttributeValue(context, "BOE_Imported3DXMLPartName", "");
		}
		
		MqlUtil.mqlCommand(context, TRIGGER_DOLLER_ONE, OFF);
		domDDPImportObj.setState(context, "Closed");
		MqlUtil.mqlCommand(context, TRIGGER_DOLLER_ONE, ON);
		jsonObject.add(KEY_SUCCESS, "Successfully updated the DDP Import Status on attribute for requested data : " +strName);
		
    } catch (Exception e) {
    	ContextUtil.abortTransaction(context);
    	jsonObject.add(KEY_ERROR, "Failed to update the DDP Import Status via Orchestator or NAF for requested data : " +strName);
    	e.printStackTrace();
    } finally {
    	ContextUtil.popContext(context);
    }
	
	return jsonObject.build().toString();
}

public String checkClassesBeforeDeletePackageOrPublications(Context context, String strId,String strState) throws Exception {
	
	DomainObject domPubObj = null;
	StringList objectSelects = new StringList();
	objectSelects.add(KEY_PHYSICALID);
	
	StringList relSelects = new StringList();
    relSelects.add(DomainConstants.SELECT_RELATIONSHIP_ID);
	JsonObjectBuilder jsonObject = Json.createObjectBuilder();
	try
    {
		ContextUtil.pushContext(context);
		ContextUtil.startTransaction(context, true);
		
		domPubObj = DomainObject.newInstance(context, strId);
		String derivedOutPutId = (String)domPubObj.getInfo(context, FROM_BOE_DERIVED_OUTPUT_RELATIONSHIP_TO_PHYSICAL_ID);
		String derivedOutPutRelId = (String)domPubObj.getInfo(context, "from[BOEDerivedOutputRelationship].id");
		
		MapList mlClassesItem = domPubObj.getRelatedObjects(context, // context
				"Protected Item", // relPatern
				DomainConstants.QUERY_WILDCARD, // typePattern
				objectSelects, // busSelects
				relSelects, // relSelects
				true, //
				false, //
				(short) 1, //
				EMPTY,
				EMPTY, 
				0);
		
    	
    	Map hmMap = null;
		int mlSize = 0;
		String strRelId[] = null;
		MqlUtil.mqlCommand(context, TRIGGER_DOLLER_ONE, OFF);
    	if (mlClassesItem!=null && !mlClassesItem.isEmpty()) {
    		mlSize = mlClassesItem.size();
    		strRelId = new String[mlSize];
    		for(int i=0;i<mlSize;i++) {
	    		hmMap = (Map)mlClassesItem.get(i);
				if(UIUtil.isNotNullAndNotEmpty((String)hmMap.get(DomainConstants.SELECT_RELATIONSHIP_ID))) {
					strRelId[i] = (String)hmMap.get(DomainConstants.SELECT_RELATIONSHIP_ID);
				}
    		}
    		
    		if(strRelId!=null && strRelId.length >0) {
    			DomainRelationship.disconnect(context, strRelId,true);
				jsonObject.add(KEY_SUCCESS, "Successfully removed IP Classes.");
			} else {
				jsonObject.add(KEY_ERROR, "Failed to remove IP Classes.");
			}
    		
    		if(UIUtil.isNotNullAndNotEmpty(derivedOutPutRelId) && UIUtil.isNotNullAndNotEmpty(derivedOutPutId)) {
				DomainRelationship.disconnect(context, derivedOutPutRelId);
				BusinessObject busObj = new BusinessObject(derivedOutPutId);
				if(busObj.exists(context))
				{
					busObj.open(context);
					domPubObj = new DomainObject(busObj);
					domPubObj.deleteObject(context);
					jsonObject.add(KEY_SUCCESS, "Successfully removed DerivedOutput.");
				}
				
			}
    		
    	} else if (mlClassesItem!=null && mlClassesItem.isEmpty()) {
    		jsonObject.add(KEY_SUCCESS, "IP Classes are not connected.");
		}
    	ContextUtil.commitTransaction(context);
    	MqlUtil.mqlCommand(context, TRIGGER_DOLLER_ONE, ON);
    } catch (Exception e) {
    	ContextUtil.abortTransaction(context);
    	jsonObject.add(KEY_ERROR, "Failed to remove IP Classes.");
    	e.printStackTrace();
    } finally {
    	ContextUtil.popContext(context);
    }
	
	return jsonObject.build().toString();
}

public String exportDDPZipFile(Context context, String strId,String strName,String strTimeZonePref) throws Exception {
	DomainObject domObj = null;
	DomainObject domPubObj = DomainObject.newInstance(context, strId);
	StringList objectSelects = new StringList();
	objectSelects.add(KEY_PHYSICALID);
	objectSelects.add("format.file.name");
	objectSelects.add("format.file.format");
	String strDDPSanderUserName = (String)PersonUtil.getFullName(context, (String)context.getUser());
	strDDPSanderUserName += STR_UNDERSCORE+PersonUtil.getEmail(context, (String)context.getUser());
	JsonObjectBuilder jsonObject = Json.createObjectBuilder();
	try
    {
		ContextUtil.pushContext(context, USER_AGENT,DomainConstants.EMPTY_STRING, DomainConstants.EMPTY_STRING);
		MapList mlDocItem = domPubObj.getRelatedObjects(context, // context
				REL_BOE_DERIVEDOUTPUT_RELATIONSHIP, // relPatern
				TYPE_DERIVEDOUTPUT_ENTITY, // typePattern
				objectSelects, // busSelects
				null, // relSelects
				false, //
				true, //
				(short) 1, //
				EMPTY,
				EMPTY, 
				0);
		
    	
    	Map hmMap = null;
		int slSize = 0;
		String strFile = null;
		String strActualFile = null;
		String strFormat = null;
		String strDrivedOutPut = null;
		String strExchangedStatus = null;
		String actualDate = null;
		SimpleDateFormat MATRIX_DATE_FORMAT = null;
		String strHostName = null;
		String strExportPath = null;
    	if (mlDocItem!=null && !mlDocItem.isEmpty()) {
    		hmMap = (Map)mlDocItem.get(0);
    		strDrivedOutPut = (String)hmMap.get(KEY_PHYSICALID);
    		strFile = (String)hmMap.get("format.file.name");
    		strActualFile = (String)hmMap.get("format.file.name");
    		strFormat = (String)hmMap.get("format.file.format");
    		strHostName = readPropertyFromPageFile(context);
    		strExportPath = readPropertyExportPathFromPageFile(context);
			strExchangedStatus = EMPTY;
			if(UIUtil.isNotNullAndNotEmpty(strFile) && UIUtil.isNotNullAndNotEmpty(strFormat) && UIUtil.isNotNullAndNotEmpty(strExportPath)) {
				MATRIX_DATE_FORMAT =new SimpleDateFormat(eMatrixDateFormat.getEMatrixDateFormat(),context.getLocale());
				actualDate = MATRIX_DATE_FORMAT.format(new Date());
				strFile = strFile.replaceAll("[\\\\/:*?\"<>|]", "");
				strFile+= PIPE+strDDPSanderUserName+PIPE+actualDate;
				domObj = DomainObject.newInstance(context, strDrivedOutPut);
				domObj.checkoutFile(context, false, strFormat,strActualFile, strExportPath);
				
				strExchangedStatus+=strFile+PIPE+"Yes|Processing||"+PIPE+strHostName+PIPE+strTimeZonePref;
				jsonObject.add(KEY_SUCCESS, "Successfully exported the DDP:"+strName+", zip file:"+strActualFile+" on location and user will be notified by export status email.");
				domPubObj.setAttributeValue(context, "BOE_TDPDDPExchangedStatus", strExchangedStatus);
				
			} else {
				jsonObject.add(KEY_ERROR, "Failed to export the DDP:"+strName+", zip file:"+strActualFile);
			}
    	} else {
			jsonObject.add(KEY_ERROR, "Failed to export the DDP:"+strName+", as zip file is not present.");
		}
		
		
		
    } catch (Exception e) {
    	jsonObject.add(KEY_ERROR, "Failed to export the DDP:"+strName+", zip file.");
    	e.printStackTrace();
    } finally {
    	ContextUtil.popContext(context);
    }
	
	return jsonObject.build().toString();
}

public void checkoutPackageDerivedOutFiles(Context context, DomainObject domObj, String strFilePath,String sValue) throws Exception {
	DomainObject domPackageObj = null;
	StringList objectSelects = new StringList();
	objectSelects.add(KEY_PHYSICALID);
    objectSelects.add(NAME);
    objectSelects.add(REVISION);
    objectSelects.add(OWNER);
    objectSelects.add(ORIGINATED);
	
    StringList relSelects = new StringList();
    relSelects.add(DomainConstants.SELECT_RELATIONSHIP_ID);
    relSelects.add(DomainConstants.SELECT_LEVEL);
    
	 ContextUtil.pushContext(context, USER_AGENT,DomainConstants.EMPTY_STRING, DomainConstants.EMPTY_STRING);
     MapList mlDocItem = domObj.getRelatedObjects(context, // context
				"TDP_PackagePublication", // relPatern
				"TDP_CollaborationPackage", // typePattern
				objectSelects, // busSelects
				relSelects, // relSelects
				true, //
				false, //
				(short) 1, //
				EMPTY,
				EMPTY, 
				0);
     
     String sId = null;
     
     if(mlDocItem!=null && !mlDocItem.isEmpty()) {
    	 Map hmDoc = (Map)mlDocItem.get(0);
    	 
    	 sId = (String)hmDoc.get(KEY_PHYSICALID);
    	 
    	 domPackageObj = DomainObject.newInstance(context, sId);
    	 
    	 MapList mlDerivedItem = domPackageObj.getRelatedObjects(context, // context
					REL_BOE_DERIVEDOUTPUT_RELATIONSHIP, // relPatern
					TYPE_DERIVEDOUTPUT_ENTITY, // typePattern
					objectSelects, // busSelects
					relSelects, // relSelects
					false, //
					true, //
					(short) 1, //
					EMPTY,
					EMPTY, 
					0);
    	 
    	 if(mlDerivedItem!=null && !mlDerivedItem.isEmpty()) {
    		 hmDoc = (Map)mlDerivedItem.get(0);
    		 sId = (String)hmDoc.get(KEY_PHYSICALID);
    		 
    		 domPackageObj = DomainObject.newInstance(context, sId);
    		 
    		 StringList slBus = new StringList();
    		 slBus.add("format.file.name");
    		 slBus.add("format.file.format");
    		 String strFile = null;
    		 String strFormat = null;
    		 
    		 try
    		    {
    		    	
    				Map hmMap = domPackageObj.getInfo(context, slBus);
    				
    				StringList slFile = new StringList();
    				StringList slFormat = new StringList();
    				int slSize = 0;
    				if(hmMap!=null && !hmMap.isEmpty()) {
    					if(hmMap.get("format.file.name") instanceof StringList) {
    						slFile = (StringList) hmMap.get("format.file.name");
    					} else if(hmMap.get("format.file.name") instanceof String) {
    						slFile.add((String)hmMap.get("format.file.name"));
    					} 
    					
    					if(hmMap.get("format.file.format") instanceof StringList) {
    						slFormat = (StringList) hmMap.get("format.file.format");
    					} else if(hmMap.get("format.file.format") instanceof String) {
    						slFormat.add((String)hmMap.get("format.file.format"));
    					}
    				}
    				
    				if(slFile!=null && !slFile.isEmpty() && slFormat!=null && !slFormat.isEmpty()) {
    					slSize = slFile.size();
    					for(int i=0;i<slSize;i++) {
    						strFile = (String)slFile.getElement(i);
    						strFormat = (String)slFormat.getElement(i);
    						if(strFile!=null) {
    							domPackageObj.checkoutFile(context, false, strFormat,strFile, strFilePath);
    							
    							if(UIUtil.isNotNullAndNotEmpty(strFile) && strFile.contains(EXT_SMALL_ZIP)) {
    								unzip(strFilePath+File.separator+strFile, strFilePath);
    								List<File> lFileList = getListOfFilesFromFolder(strFilePath);
    								if ((lFileList != null)&& (lFileList.size() > 0)) {
    									
    						    		for (File file : lFileList) {
    						    			strFile = file.getName();
    						    			
    										if(strFile!=null && strFile.contains(EXT_SMALL_ZIP) && !strFile.contains("prd-") && file.exists() && !file.isDirectory()) {
    											file.delete();
    										}
    									}
    								}
    							}
    						}
    					}
    				}
    				
    		    } catch (Exception e) {
    		    	e.printStackTrace();
    		    }
    		 
    	 }
    	 
    	 
     } 
     ContextUtil.popContext(context);
	
}

public void unzipFile(String strFile, String strFilePath) throws Exception {

    byte[] buffer = new byte[BUFFER_SIZE]; // 256 KB buffer — efficient for large files

    // Wrap FileInputStream in BufferedInputStream so the ZipInputStream reads in large
    // chunks from disk rather than byte-by-byte.  For a 1 GB+ zip this avoids millions
    // of small system calls and cuts extraction time significantly.
    try (ZipInputStream zis = new ZipInputStream(
            new BufferedInputStream(new FileInputStream(strFilePath + File.separator + strFile), BUFFER_SIZE))) {

        ZipEntry zipEntry = zis.getNextEntry();
        while (zipEntry != null) {
            File newFile = newFile(strFilePath, zipEntry);
            if (zipEntry.isDirectory()) {
                if (!newFile.isDirectory() && !newFile.mkdirs()) {
                    throw new IOException("Failed to create directory " + newFile);
                }
            } else {
                File parent = newFile.getParentFile();
                if (!parent.isDirectory() && !parent.mkdirs()) {
                    throw new IOException("Failed to create directory " + parent);
                }
                // BufferedOutputStream avoids a kernel-mode flush on every write call.
                // Using Files.newOutputStream gives a cleaner channel-backed stream on most JVMs.
                try (BufferedOutputStream bos = new BufferedOutputStream(
                        new FileOutputStream(newFile), BUFFER_SIZE)) {
                    int length;
                    while ((length = zis.read(buffer)) > 0) {
                        bos.write(buffer, 0, length);
                    }
                    // bos.flush() is implicit on close, but be explicit for clarity
                }
            }
            zis.closeEntry();
            zipEntry = zis.getNextEntry();
        }
    }
}

public File newFile(String destinationDir, ZipEntry zipEntry) throws Exception {
	File destDirFile = new File(destinationDir);
    File destFile = new File(destDirFile, zipEntry.getName());
    String destDirPath = destDirFile.getCanonicalPath();
    String destFilePath = destFile.getCanonicalPath();
    if (!destFilePath.startsWith(destDirPath + File.separator)) {
        throw new IOException("Entry is outside of the target dir: " + zipEntry.getName());
    }
    return destFile;
}


public void checkInFileOfPartXML(Context context, DomainObject domDerivedObj, StringList slPartsName, String strFilePath) throws Exception {
	int slLen = slPartsName.size();
	StringList slPartInfo = null;
	String sPartInfo = null;
	if(slPartsName!=null && !slPartsName.isEmpty()) {
		for(int i=0;i<slLen;i++) {
			sPartInfo = (String)slPartsName.elementAt(i);
			if(UIUtil.isNotNullAndNotEmpty(sPartInfo)) {
				slPartInfo = FrameworkUtil.split(sPartInfo, PIPE);
				domDerivedObj.checkinFile(context, true, false, EMPTY, "Input", slPartInfo.elementAt(0), strFilePath);
			}
		}
	}
}


public StringBuilder writeHTMLContent(Context context, DomainObject domObj, Map hmMap,MapList mlChildItem,String strFilePath,String strName, String tempModelName) throws Exception {
	StringBuilder sb = new StringBuilder();
	if(mlChildItem!=null && UIUtil.isNullOrEmpty(tempModelName))
		sb.append("<!doctype html><html><head><title>CAD Model Manifest</title></head><body>");
	else if(mlChildItem!=null && UIUtil.isNotNullAndNotEmpty(tempModelName) && tempModelName.contains("Architecture"))
		sb.append("<!doctype html><html><head><title>Architecture Model Manifest</title></head><body>");
	else if(mlChildItem!=null && UIUtil.isNotNullAndNotEmpty(tempModelName) && tempModelName.contains("Requirement"))
		sb.append("<!doctype html><html><head><title>Requirement Model Manifest</title></head><body>");
	else if(mlChildItem!=null && UIUtil.isNotNullAndNotEmpty(tempModelName) && tempModelName.contains("Behavioral"))
		sb.append("<!doctype html><html><head><title>Behavioral Model Manifest</title></head><body>");
	else if(mlChildItem==null && UIUtil.isNullOrEmpty(tempModelName))
		sb.append("<!doctype html><html><head><title>Digital Data Package Manifest</title></head><body>");
	
	addBoeingLogoTable(sb,mlChildItem,tempModelName);
	
	if(mlChildItem!=null && !mlChildItem.isEmpty()) {
		addIndexerTable(sb,hmMap,mlChildItem,tempModelName);
		addModelManifestInformationTable(sb,hmMap);
		addPartsSummaryTable(context,sb,mlChildItem,tempModelName);
		addCADPartModelManifestTable(context,sb,mlChildItem,tempModelName);
	} else {
		addIndexerTable(sb,hmMap,mlChildItem,null);
		addPackageManifestTable(context,sb,hmMap);
		//appendCadManiferstContent(context,sb,strName,strFilePath);
	}
	sb.append("</body></html>");
	return sb;
}

public void appendCadManiferstContent(Context context, StringBuilder sb, String sName, String strFilePath) throws Exception {
	String line = null;
	try {
		//to[TDP_PackagePublication].from.name
        File htmlFile = new File(strFilePath+File.separator+"TempDirectory"+File.separator+"CADManifest_"+sName+".html");
        
        try (Scanner scanner = new Scanner(htmlFile)) {
            while (scanner.hasNextLine()) {
                line = scanner.nextLine();
                if(UIUtil.isNotNullAndNotEmpty(line)) {
                	line = line.replace("<tbody><tr><td style='text-align:center'><a href='https://www.boeing.co.uk/resources/images/boeing_logo.png'><img alt='' src='https://www.boeing.co.uk/resources/images/boeing_logo.png' style='height:132px; width:350px' /></a></td></tr></tbody>", "");
                	sb.append(line);
                }
            }
        } catch (FileNotFoundException e) {
            System.out.println("File not found: " + e.getMessage());
        }
    } catch (Exception e) {
        e.printStackTrace();
    }
	
}



public void addBoeingLogoTable(StringBuilder sb,MapList mlChildItem, String tempModelName) throws Exception {
	
	if(mlChildItem!=null && UIUtil.isNullOrEmpty(tempModelName))
		sb.append("<table align='center' border='0' cellpadding='1' cellspacing='1' style='width:500px'><tbody><tr><td style='text-align:center;background-color: #0032a0;'><img alt='description' src='boeing-logo-white.svg' style='height:132px; width:350px' /></td></tr></tbody></table><h1><p style='text-align:center'><span style='font-family:Arial,Helvetica,sans-serif'><strong>CAD Model Manifest</span></strong></p></h1>");
	else if(mlChildItem!=null && UIUtil.isNotNullAndNotEmpty(tempModelName) && tempModelName.contains("Architecture"))
		sb.append("<table align='center' border='0' cellpadding='1' cellspacing='1' style='width:500px'><tbody><tr><td style='text-align:center;background-color: #0032a0;'><img alt='description' src='boeing-logo-white.svg' style='height:132px; width:350px' /></td></tr></tbody></table><h1><p style='text-align:center'><span style='font-family:Arial,Helvetica,sans-serif'><strong>Architecture Model Manifest</span></strong></p></h1>");
	else if(mlChildItem!=null && UIUtil.isNotNullAndNotEmpty(tempModelName) && tempModelName.contains("Requirement"))
		sb.append("<table align='center' border='0' cellpadding='1' cellspacing='1' style='width:500px'><tbody><tr><td style='text-align:center;background-color: #0032a0;'><img alt='description' src='boeing-logo-white.svg' style='height:132px; width:350px' /></td></tr></tbody></table><h1><p style='text-align:center'><span style='font-family:Arial,Helvetica,sans-serif'><strong>Requirement Model Manifest</span></strong></p></h1>");
	else if(mlChildItem!=null && UIUtil.isNotNullAndNotEmpty(tempModelName) && tempModelName.contains("Behavioral"))
		sb.append("<table align='center' border='0' cellpadding='1' cellspacing='1' style='width:500px'><tbody><tr><td style='text-align:center;background-color: #0032a0;'><img alt='description' src='boeing-logo-white.svg' style='height:132px; width:350px' /></td></tr></tbody></table><h1><p style='text-align:center'><span style='font-family:Arial,Helvetica,sans-serif'><strong>Behavioral Model Manifest</span></strong></p></h1>");
	else if(mlChildItem==null && UIUtil.isNullOrEmpty(tempModelName))
		sb.append("<table align='center' border='0' cellpadding='1' cellspacing='1' style='width:500px'><tbody><tr><td style='text-align:center;background-color: #0032a0;'><img alt='description' src='boeing-logo-white.svg' style='height:132px; width:350px' /></td></tr></tbody></table><h1><p style='text-align:center'><span style='font-family:Arial,Helvetica,sans-serif'><strong>Package Manifest</span></strong></p></h1>");
	
	sb.append("<hr/><hr/>");
}

public void addIndexerTable(StringBuilder sb, Map hmMap, MapList mlChildItem, String tempModelName) throws Exception {
	Map mlMap = null;
	int mlSize = 0;
	sb.append("<h2 id='Index'><p style='text-align:justify'><strong><span style='font-family:Arial,Helvetica,sans-serif'><span style='font-size:18px'>Index</h2>");
	if(!hmMap.isEmpty() && mlChildItem!=null && !mlChildItem.isEmpty()) {
		mlSize = mlChildItem.size();
		sb.append("<p><p style='margin-left:40px'><a href='#ModelManifestInformation'>1. Model Manifest Information</a></p></p>");
		sb.append("<p><p style='margin-left:40px'><a href='#PartsSummary'>2. Summary of parts of the CAD product</a></p></p>");
		sb.append("<p><p style='margin-left:40px'><a href='#CADPartModelManifest'>3. CAD Part Model Manifest</a></p></p>");
		for(int i=0;i<mlSize;i++) {
			mlMap = (Map)mlChildItem.get(i);
			if(((String)mlMap.get(TYPE))=="Document")
				sb.append("<p><p style='margin-left:60px'><a href='#Part "+(i+1)+"'>3."+(i+1)+". "+mlMap.get(SELECT_ATTRIBUTE_TITLE)+"</a></p></p>");
			else
				sb.append("<p><p style='margin-left:60px'><a href='#Part "+(i+1)+"'>3."+(i+1)+". "+mlMap.get("attribute[PLMEntity.V_Name]")+"</a></p></p>");
		}
	} else if(!hmMap.isEmpty() && mlChildItem!=null && mlChildItem.isEmpty()) {
		sb.append("<p><p style='margin-left:40px'><a href='#ModelManifestInformation'>1. Model Manifest Information</a></p></p>");
	} else if(!hmMap.isEmpty() && mlChildItem!=null) {
		sb.append("<p><p style='margin-left:40px'><a href='#ModelManifestInformation'>1. Package Manifest Information</a></p></p>");
	}
	sb.append("<hr/><hr/>");
}

public void addModelManifestInformationTable(StringBuilder sb, Map hmMap) throws Exception {
	sb.append("<h2 id='ModelManifestInformation'><p style='text-align:justify'><strong><span style='font-family:Arial,Helvetica,sans-serif'><span style='font-size:18px'>1. Model Manifest Information</span></span></strong></p></h2>");
	sb.append("<table align='center' border='1' cellpadding='5' cellspacing='1'>");
	sb.append("<tbody>");
	sb.append("</tbody>");
	
	sb.append("<tr>");
	sb.append("<th scope='row' style='background-color:#0032a0'><span style='font-family:Arial,Helvetica,sans-serif'><span style='color:#ffffff'><span style='font-size:14px'><span style='background-color:#0032a0'>Name of CAD Product</span></span></span></span></th>");
	sb.append("<td style='text-align:center'><span style='font-family:Arial,Helvetica,sans-serif'><span style='font-size:14px'>"+hmMap.get(NAME)+"</span></span></td>");
	sb.append("</tr>");
	
	sb.append("<tr>");
	sb.append("<th scope='row' style='background-color:#0032a0'><span style='font-family:Arial,Helvetica,sans-serif'><span style='color:#ffffff'><span style='font-size:14px'><span style='background-color:#0032a0'>Model manifest creation date</span></span></span></span></th>");
	sb.append("<td style='text-align:center'><span style='font-family:Arial,Helvetica,sans-serif'><span style='font-size:14px'>"+hmMap.get(ORIGINATED)+"</span></span></td>");
	sb.append("</tr>");
	
	sb.append("<tr>");
	sb.append("<th scope='row' style='background-color:#0032a0'><span style='font-family:Arial,Helvetica,sans-serif'><span style='color:#ffffff'><span style='font-size:14px'><span style='background-color:#0032a0'>Model Manifest Creator</span></span></span></span></th>");
	sb.append("<td style='text-align:center'><span style='font-family:Arial,Helvetica,sans-serif'><span style='font-size:14px'>"+hmMap.get(OWNER)+"</span></span></td>");
	sb.append("</tr>");
	
	sb.append("<tr>");
	sb.append("<th scope='row' style='background-color:#0032a0'><span style='font-family:Arial,Helvetica,sans-serif'><span style='color:#ffffff'><span style='font-size:14px'><span style='background-color:#0032a0'>Contract Number</span></span></span></span></th>");
	sb.append("<td style='text-align:center'><span style='font-family:Arial,Helvetica,sans-serif'><span style='font-size:14px'>"+""+"</span></span></td>");
	sb.append("</tr>");
	
	sb.append("</table>");
	sb.append("<h4 style='text-align:right'><span style='font-family:Arial,Helvetica,sans-serif'><a href='#Index'>[Back to index]</span></a></h4>");
	sb.append("<hr/><hr/>");
}

public void addPartsSummaryTable(Context context,StringBuilder sb, MapList mlChildItem, String tempModelName) throws Exception {
	Map hmMap = null;
	int mlSize = 0;
	boolean isPart = false;
	counter = 0;
	if(mlChildItem!=null) {
		mlSize = mlChildItem.size();
		sb.append("<h2 id='PartsSummary'><p><strong><span style='font-family:Arial,Helvetica,sans-serif'><span style='font-size:18px'>2. Summary of parts of the CAD product</span></span></strong></p></h2>");
		sb.append("<table align='center' border='1' cellpadding='5' cellspacing='1'>");
		sb.append("<thead>");
		sb.append("<tr>");
		sb.append("<th scope='col' style='background-color:#0032a0'><span style='color:#ffffff'><span style='font-size:14px'><span style='font-family:Arial,Helvetica,sans-serif'>&nbsp; Item&nbsp;&nbsp;</span></span></span></th>");
		sb.append("<th scope='col' style='background-color:#0032a0; text-align:center; vertical-align:middle'><span style='color:#ffffff'><span style='font-size:14px'><span style='font-family:Arial,Helvetica,sans-serif'>&nbsp; CAD Part Name&nbsp; </span></span></span></th>");
		sb.append("<th scope='col' style='background-color:#0032a0'><span style='color:#ffffff'><span style='font-size:14px'><span style='font-family:Arial,Helvetica,sans-serif'>&nbsp; Identifier&nbsp;&nbsp;</span></span></span></th>");
		sb.append("</tr>");
		sb.append("</thead>");
		sb.append("<tbody>");
		for(int i=0;i<mlSize;i++) {
			counter++;
			hmMap = (Map)mlChildItem.get(i);
			sb.append("<tr>");
			sb.append("<td style='text-align:center; vertical-align:middle'>"+(counter)+"</td>");
			if(((String)hmMap.get(TYPE))=="Document"){
				sb.append("<td style='text-align:center; vertical-align:middle'>"+(String)hmMap.get(SELECT_ATTRIBUTE_TITLE)+"</td>");
				isPart = false;
			}
			else
			{
				sb.append("<td style='text-align:center; vertical-align:middle'>"+(String)hmMap.get("attribute[PLMEntity.V_Name]")+"</td>");
				isPart = true;
			}
			
			sb.append("<td style='text-align:center; vertical-align:middle'>"+(String)hmMap.get(NAME)+"</td>");
			sb.append("</tr>");
			
			if(isPart){
				DomainObject domObj = DomainObject.newInstance(context, (String)hmMap.get(KEY_PHYSICALID));
				
				StringList objectSelects = new StringList();
				objectSelects.add(KEY_PHYSICALID);
				objectSelects.add(NAME);
				objectSelects.add(REVISION);
				objectSelects.add(OWNER);
				objectSelects.add(ORIGINATED);
				objectSelects.add(ORGANIZATION);
				objectSelects.add(PROJECT);
				objectSelects.add(DESCRIPTION);
				objectSelects.add(CURRENT);
				objectSelects.add(SELECT_ATTRIBUTE_TITLE);
				objectSelects.add(CURRENT_DOT_ACTUAL);
				objectSelects.add(STATE_RELEASED_ACTUAL_STR);
				objectSelects.add(STATE_RELEASED_ACTUAL);
				objectSelects.add(STATE_FROZEN_ACTUAL);
				objectSelects.add(STATE_FROZEN_ACTUAL_STR);
				objectSelects.add(TO_PROTECTED_ITEM_FROM_EXPORT_CONTROL_CLASS_NAME);
				objectSelects.add(TO_PROTECTED_ITEM_FROM_IP_CONTROL_CLASS_NAME);
				objectSelects.add(SELECT_BOE_TDP_CONSUMING_APPLICATION);
				objectSelects.add(SELECT_BOE_TDP_RECEIVING_ORGANIZATION_NAME);
				
				objectSelects.addAll(busSelectManifest());
				
				
				StringList relSelects = new StringList();
				relSelects.add(DomainConstants.SELECT_RELATIONSHIP_ID);
				relSelects.add(DomainConstants.SELECT_LEVEL);
				MapList mlChItem = domObj.getRelatedObjects(context, // context
					"VPMInstance,VPMRepInstance,BundleFastenerInstance,PLMFst_FlexibleFastenerInstance", // relPatern
					DomainConstants.QUERY_WILDCARD, // typePattern
					objectSelects, // busSelects
					relSelects, // relSelects
					false, //
					true, //
					(short) 0, //
					EMPTY,
					EMPTY, 
					0);
				if(mlChItem.size()>0) {
					for (int ii = 0; ii < mlChItem.size(); ii++) {
						counter++;
						hmMap = (Map)mlChItem.get(ii);
						sb.append("<tr>");
						sb.append("<td style='text-align:center; vertical-align:middle'>"+(counter)+"</td>");
						sb.append("<td style='text-align:center; vertical-align:middle'>"+(String)hmMap.get("attribute[PLMEntity.V_Name]")+"</td>");
						sb.append("<td style='text-align:center; vertical-align:middle'>"+(String)hmMap.get(NAME)+"</td>");
						sb.append("</tr>");
						
					} 
				} 	
			}
			
		}
		sb.append("</tbody>");
		sb.append("</table>");
		sb.append("<h4 style='text-align:right'><span style='font-family:Arial,Helvetica,sans-serif'><a href='#Index'>[Back to index]</span></a></h4>");
		sb.append("<hr/><hr/>");
	}
	
}


public void addPackageManifestTable(Context context,StringBuilder sb, Map hmMap) throws Exception {
	sb.append("<h2 id='CADPartModelManifest'><p><strong><span style='font-family:Arial,Helvetica,sans-serif'><span style='font-size:18px'>1. Package Manifest Information</span></span></strong></p></h2>");
	
    if(((String)hmMap.get(TYPE))!="Document")
		sb.append("<h3 id='Part 1'><p style = 'margin-left:40px'><u><span style='font-family:Arial,Helvetica,sans-serif'><strong><span style='font-size:16px'>1.1 "+(String)hmMap.get(SELECT_ATTRIBUTE_TITLE)+"</span></strong></span></u></p></h3>");
	else
		sb.append("<h3 id='Part 1'><p style = 'margin-left:40px'><u><span style='font-family:Arial,Helvetica,sans-serif'><strong><span style='font-size:16px'>1.1 "+(String)hmMap.get("attribute[PLMEntity.V_Name]")+"</span></strong></span></u></p></h3>");
	sb.append("<table align='center' border='1' cellpadding='5' cellspacing='1'>");
	sb.append("<thead>");
	sb.append("<tr>");
	sb.append("<th colspan='2' scope='row' style='background-color:#0032a0; text-align:center; vertical-align:middle; width:250px'><span style='font-size:14px'><span style='color:#ffffff'><span style='font-family:Arial,Helvetica,sans-serif'>General Product Lifecycle Information</span></span></span></th>");
	sb.append("</tr>");
	sb.append("</thead>");
	addPartAttrInfo(sb,hmMap);
	sb.append("</table>");
	sb.append("<p style='margin-left:40px'>&nbsp;</p>");
	sb.append("<table align='center' border='1' cellpadding='5' cellspacing='1' style='width:500px'>");
	sb.append("<thead><tr><th colspan='2' scope='row' style='background-color:#0032a0; text-align:center; vertical-align:middle; width:250px'><span style='font-size:14px'><span style='color:#ffffff'><span style='font-family:Arial,Helvetica,sans-serif'>Integration and Execution</span></span></span></th></tr></thead>");
	sb.append("<tbody><tr><th scope='row' style='background-color:#0032a0; text-align:center; vertical-align:middle; width:250px'><span style='font-size:14px'><span style='color:#ffffff'><span style='font-family:Arial,Helvetica,sans-serif'>Development Operative System</span></span></span></th>");
	sb.append("<td style='text-align:center; vertical-align:middle'><span style='font-size:14px'><span style='font-family:Arial,Helvetica,sans-serif'>Unix</span></span></td></tr></tr></thead>");
	sb.append("<tbody><tr><th scope='row' style='background-color:#0032a0; text-align:center; vertical-align:middle; width:250px'><span style='font-size:14px'><span style='color:#ffffff'><span style='font-family:Arial,Helvetica,sans-serif'>Development Tool</span></span></span></th>");
	sb.append("<td style='text-align:center; vertical-align:middle'><span style='font-size:14px'><span style='font-family:Arial,Helvetica,sans-serif'>3DX PLM</span></span></td></tr></tr></tbody>");
	sb.append("</table>");
	sb.append("<h4 style='text-align:right'><span style='font-family:Arial,Helvetica,sans-serif'><a href='#Index'>[Back to index]</span></a></h4>");
	sb.append("<hr />");
    
}

public void addCADPartModelManifestTable(Context context,StringBuilder sb, MapList mlChildItem, String tempModelName) throws Exception {
	Map hmMap = null;
	Map hmTemp = null;
	counter = 0;
	int mlSize = mlChildItem.size();
	sb.append("<h2 id='CADPartModelManifest'><p><strong><span style='font-family:Arial,Helvetica,sans-serif'><span style='font-size:18px'>3. CAD Part Model Manifest</span></span></strong></p></h2>");
	for(int i=0;i<mlSize;i++) {
		hmMap = (Map)mlChildItem.get(i);
		counter++;
		hmTemp = new HashMap();
		
		if(hmMap.get(TO_PROTECTED_ITEM_FROM_EXPORT_CONTROL_CLASS_NAME)!=null) {
	    	hmTemp.put("ExportControl", hmMap.get(TO_PROTECTED_ITEM_FROM_EXPORT_CONTROL_CLASS_NAME).toString());
		}
	    else {
	    	hmTemp.put("ExportControl", "");
	    }
	    
	    if(hmMap.get(TO_PROTECTED_ITEM_FROM_IP_CONTROL_CLASS_NAME)!=null) {
	    	hmTemp.put(STR_COPYRIGHT, hmMap.get(TO_PROTECTED_ITEM_FROM_IP_CONTROL_CLASS_NAME).toString());
	    }
	    else {
	    	
	    	hmTemp.put(STR_COPYRIGHT, BOEING_PROPRIETARY);
	    }
	    
	    
	    hmTemp.put("License", JAXA);
	    hmTemp.put(UNIQUE_ID, hmMap.get(KEY_PHYSICALID));
	    hmTemp.put("Name", hmMap.get(NAME));
	    hmTemp.put("CreatedBy", (String)PersonUtil.getFullName(context, (String)hmMap.get(OWNER)));
	    hmTemp.put("ModifiedBy", (String)PersonUtil.getFullName(context, (String)hmMap.get(OWNER)));
	    hmTemp.put("Organization", BOEING);
		hmTemp.put("DeveloperCompanyID", hmMap.get(OWNER));
	    hmTemp.put("MaturityState", hmMap.get(CURRENT));
	    hmTemp.put("VersionID", hmMap.get(REVISION));
	    hmTemp.put("CreatedOn", hmMap.get(ORIGINATED));
	    hmTemp.put("CreationDateFormat", "M/D/Y");
	    hmTemp.put("VersionReleaseDate", hmMap.get(STATE_RELEASED_ACTUAL));
	    hmTemp.put("ReleaseDateFormat", "M/D/Y");
	    hmTemp.put("LastModifiedOn", hmMap.get(CURRENT_DOT_ACTUAL));
	    hmTemp.put("ModificationDateFormat", "M/D/Y");
		hmTemp.put("VersionID", hmMap.get(REVISION));
	    hmTemp.put("ApprovalDateFormat", "M/D/Y");
	    hmTemp.put("DevOS", UNIX);
	    hmTemp.put("DevTool", _3DX_PLM);
		
		if(((String)hmMap.get(TYPE))=="Document")
			sb.append("<h3 id='Part 1'><p style = 'margin-left:40px'><u><span style='font-family:Arial,Helvetica,sans-serif'><strong><span style='font-size:16px'>3."+(counter)+DOT+(String)hmMap.get(SELECT_ATTRIBUTE_TITLE)+"</span></strong></span></u></p></h3>");
		else
			sb.append("<h3 id='Part 1'><p style = 'margin-left:40px'><u><span style='font-family:Arial,Helvetica,sans-serif'><strong><span style='font-size:16px'>3."+(counter)+DOT+(String)hmMap.get("attribute[PLMEntity.V_Name]")+"</span></strong></span></u></p></h3>");
		sb.append("<table align='center' border='1' cellpadding='5' cellspacing='1'>");
		sb.append("<thead>");
		sb.append("<tr>");
		sb.append("<th colspan='2' scope='row' style='background-color:#0032a0; text-align:center; vertical-align:middle; width:250px'><span style='font-size:14px'><span style='color:#ffffff'><span style='font-family:Arial,Helvetica,sans-serif'>General Product Lifecycle Information</span></span></span></th>");
		sb.append("</tr>");
		sb.append("</thead>");
		addPartAttrInfo(sb,hmTemp);
		sb.append("</table>");
		sb.append("<p style='margin-left:40px'>&nbsp;</p>");
		sb.append("<table align='center' border='1' cellpadding='5' cellspacing='1' style='width:500px'>");
		sb.append("<thead><tr><th colspan='2' scope='row' style='background-color:#0032a0; text-align:center; vertical-align:middle; width:250px'><span style='font-size:14px'><span style='color:#ffffff'><span style='font-family:Arial,Helvetica,sans-serif'>Integration and Execution</span></span></span></th></tr></thead>");
		sb.append("<tbody><tr><th scope='row' style='background-color:#0032a0; text-align:center; vertical-align:middle; width:250px'><span style='font-size:14px'><span style='color:#ffffff'><span style='font-family:Arial,Helvetica,sans-serif'>Development Operative System</span></span></span></th>");
		sb.append("<td style='text-align:center; vertical-align:middle'><span style='font-size:14px'><span style='font-family:Arial,Helvetica,sans-serif'>Unix</span></span></td></tr></tr></thead>");
		sb.append("<tbody><tr><th scope='row' style='background-color:#0032a0; text-align:center; vertical-align:middle; width:250px'><span style='font-size:14px'><span style='color:#ffffff'><span style='font-family:Arial,Helvetica,sans-serif'>Development Tool</span></span></span></th>");
		sb.append("<td style='text-align:center; vertical-align:middle'><span style='font-size:14px'><span style='font-family:Arial,Helvetica,sans-serif'>3DX PLM</span></span></td></tr></tr></tbody>");
		sb.append("</table>");
		sb.append("<h4 style='text-align:right'><span style='font-family:Arial,Helvetica,sans-serif'><a href='#Index'>[Back to index]</span></a></h4>");
		sb.append("<hr />");
		
		DomainObject domObj = DomainObject.newInstance(context, (String)hmMap.get(KEY_PHYSICALID));
		
		getChildPartDetailsForHTML(context, domObj, hmMap, sb);
	
	}
	
	
}

private void getChildPartDetailsForHTML(Context context,DomainObject domObj, Map hmMap, StringBuilder sb) throws Exception {
	
	StringList objectSelects = new StringList();
	objectSelects.add(KEY_PHYSICALID);
	objectSelects.add(NAME);
	objectSelects.add(REVISION);
	objectSelects.add(OWNER);
	objectSelects.add(ORIGINATED);
	objectSelects.add(ORGANIZATION);
	objectSelects.add(PROJECT);
	objectSelects.add(DESCRIPTION);
	objectSelects.add(CURRENT);
	objectSelects.add(SELECT_ATTRIBUTE_TITLE);
	objectSelects.add(CURRENT_DOT_ACTUAL);
	objectSelects.add(STATE_RELEASED_ACTUAL_STR);
	objectSelects.add(STATE_RELEASED_ACTUAL);
	objectSelects.add(STATE_FROZEN_ACTUAL);
	objectSelects.add(STATE_FROZEN_ACTUAL_STR);
	objectSelects.add(TO_PROTECTED_ITEM_FROM_EXPORT_CONTROL_CLASS_NAME);
	objectSelects.add(TO_PROTECTED_ITEM_FROM_IP_CONTROL_CLASS_NAME);
	objectSelects.add(SELECT_BOE_TDP_CONSUMING_APPLICATION);
	objectSelects.add(SELECT_BOE_TDP_RECEIVING_ORGANIZATION_NAME);
	
	objectSelects.addAll(busSelectManifest());
	
	
	StringList relSelects = new StringList();
	relSelects.add(DomainConstants.SELECT_RELATIONSHIP_ID);
	relSelects.add(DomainConstants.SELECT_LEVEL);
	MapList mlChItem = domObj.getRelatedObjects(context, // context
		"VPMInstance,VPMRepInstance,BundleFastenerInstance,PLMFst_FlexibleFastenerInstance", // relPatern
		DomainConstants.QUERY_WILDCARD, // typePattern
		objectSelects, // busSelects
		relSelects, // relSelects
		false, //
		true, //
		(short) 0, //
		EMPTY,
		EMPTY, 
		0);
	if(mlChItem.size()>0) {
		for (int ii = 0; ii < mlChItem.size(); ii++) {
			hmMap = (Map)mlChItem.get(ii);
			counter++;
			updateChildPartDetailsForHTML(context, hmMap, sb);
		} 
	}
	
}

private void updateChildPartDetailsForHTML(Context context,Map hmMap, StringBuilder sb) throws Exception {

	Map hmTemp = new HashMap();
	
	if(hmMap.get(TO_PROTECTED_ITEM_FROM_EXPORT_CONTROL_CLASS_NAME)!=null) {
		hmTemp.put("ExportControl", hmMap.get(TO_PROTECTED_ITEM_FROM_EXPORT_CONTROL_CLASS_NAME).toString());
	}
	else {
		hmTemp.put("ExportControl", "");
	}
	
	if(hmMap.get(TO_PROTECTED_ITEM_FROM_IP_CONTROL_CLASS_NAME)!=null) {
		hmTemp.put(STR_COPYRIGHT, hmMap.get(TO_PROTECTED_ITEM_FROM_IP_CONTROL_CLASS_NAME).toString());
	}
	else {
		
		hmTemp.put(STR_COPYRIGHT, BOEING_PROPRIETARY);
	}
	
	
	hmTemp.put("License", JAXA);
	hmTemp.put(UNIQUE_ID, hmMap.get(KEY_PHYSICALID));
	hmTemp.put("Name", hmMap.get(NAME));
	
	hmTemp.put("CreatedBy", (String)PersonUtil.getFullName(context, (String)hmMap.get(OWNER)));
	hmTemp.put("ModifiedBy", (String)PersonUtil.getFullName(context, (String)hmMap.get(OWNER)));
	hmTemp.put("Organization", BOEING);
	hmTemp.put("DeveloperCompanyID", hmMap.get(OWNER));
	hmTemp.put("MaturityState", hmMap.get(CURRENT));
	hmTemp.put("VersionID", hmMap.get(REVISION));
	hmTemp.put("CreatedOn", hmMap.get(ORIGINATED));
	hmTemp.put("CreationDateFormat", "M/D/Y");
	hmTemp.put("VersionReleaseDate", hmMap.get(STATE_RELEASED_ACTUAL));
	hmTemp.put("ReleaseDateFormat", "M/D/Y");
	hmTemp.put("LastModifiedOn", hmMap.get(CURRENT_DOT_ACTUAL));
	hmTemp.put("ModificationDateFormat", "M/D/Y");
	hmTemp.put("VersionID", hmMap.get(REVISION));
	hmTemp.put("ApprovalDateFormat", "M/D/Y");
	hmTemp.put("DevOS", UNIX);
	hmTemp.put("DevTool", _3DX_PLM);
	
	if(((String)hmMap.get(TYPE))=="Document")
		sb.append("<h3 id='Part 1'><p style = 'margin-left:40px'><u><span style='font-family:Arial,Helvetica,sans-serif'><strong><span style='font-size:16px'>3."+(counter)+DOT+(String)hmMap.get(SELECT_ATTRIBUTE_TITLE)+"</span></strong></span></u></p></h3>");
	else
		sb.append("<h3 id='Part 1'><p style = 'margin-left:40px'><u><span style='font-family:Arial,Helvetica,sans-serif'><strong><span style='font-size:16px'>3."+(counter)+DOT+(String)hmMap.get("attribute[PLMEntity.V_Name]")+"</span></strong></span></u></p></h3>");
	sb.append("<table align='center' border='1' cellpadding='5' cellspacing='1'>");
	sb.append("<thead>");
	sb.append("<tr>");
	sb.append("<th colspan='2' scope='row' style='background-color:#0032a0; text-align:center; vertical-align:middle; width:250px'><span style='font-size:14px'><span style='color:#ffffff'><span style='font-family:Arial,Helvetica,sans-serif'>General Product Lifecycle Information</span></span></span></th>");
	sb.append("</tr>");
	sb.append("</thead>");
	
	addPartAttrInfo(sb,hmTemp);
	sb.append("</table>");
	sb.append("<p style='margin-left:40px'>&nbsp;</p>");
	sb.append("<table align='center' border='1' cellpadding='5' cellspacing='1' style='width:500px'>");
	sb.append("<thead><tr><th colspan='2' scope='row' style='background-color:#0032a0; text-align:center; vertical-align:middle; width:250px'><span style='font-size:14px'><span style='color:#ffffff'><span style='font-family:Arial,Helvetica,sans-serif'>Integration and Execution</span></span></span></th></tr></thead>");
	sb.append("<tbody><tr><th scope='row' style='background-color:#0032a0; text-align:center; vertical-align:middle; width:250px'><span style='font-size:14px'><span style='color:#ffffff'><span style='font-family:Arial,Helvetica,sans-serif'>Development Operative System</span></span></span></th>");
	sb.append("<td style='text-align:center; vertical-align:middle'><span style='font-size:14px'><span style='font-family:Arial,Helvetica,sans-serif'>Unix</span></span></td></tr></tr></thead>");
	sb.append("<tbody><tr><th scope='row' style='background-color:#0032a0; text-align:center; vertical-align:middle; width:250px'><span style='font-size:14px'><span style='color:#ffffff'><span style='font-family:Arial,Helvetica,sans-serif'>Development Tool</span></span></span></th>");
	sb.append("<td style='text-align:center; vertical-align:middle'><span style='font-size:14px'><span style='font-family:Arial,Helvetica,sans-serif'>3DX PLM</span></span></td></tr></tr></tbody>");
	sb.append("</table>");
	sb.append("<h4 style='text-align:right'><span style='font-family:Arial,Helvetica,sans-serif'><a href='#Index'>[Back to index]</span></a></h4>");
	sb.append("<hr />");
	
}

public void addPartAttrInfo(StringBuilder sb, Map<String, String> hmMap) throws Exception {
	String strValue = null;
	String strKey = null;
	Map<String, String> hmMapTemp = new HashMap<String, String>();
	hmMapTemp.putAll(hmMap);
	
	Iterator<Map.Entry<String, String>> iterator = hmMapTemp.entrySet().iterator();
	while (iterator.hasNext()) {
		Map.Entry<String, String> entry = iterator.next();
		strValue = entry.getValue();
		strKey = entry.getKey();
		
		if(UIUtil.isNotNullAndNotEmpty(strKey) && UIUtil.isNotNullAndNotEmpty(strValue)) {
			
			if(UIUtil.isNotNullAndNotEmpty(strKey) && strKey.equals(KEY_PHYSICALID))
				strKey = UNIQUE_ID;
			else if(UIUtil.isNotNullAndNotEmpty(strKey) && strKey.equals(PROJECT))
				strKey = "ProjectName";
			else if(UIUtil.isNotNullAndNotEmpty(strKey) && strKey.equals(DESCRIPTION))
				strKey = "Description";
			else if(UIUtil.isNotNullAndNotEmpty(strKey) && strKey.equals(CURRENT))
				strKey = "MaturityState";
			else if(UIUtil.isNotNullAndNotEmpty(strKey) && strKey.equals(OWNER))
				strKey = "CreatedBy";
			else if(UIUtil.isNotNullAndNotEmpty(strKey) && strKey.equals(ORIGINATED))
				strKey = "CreatedOn";
			else if(UIUtil.isNotNullAndNotEmpty(strKey) && strKey.equals(CURRENT_DOT_ACTUAL))
				strKey = "LastModifiedOn";
			else if(UIUtil.isNotNullAndNotEmpty(strKey) && strKey.equals(STATE_RELEASED_ACTUAL_STR))
				strKey = "VersionReleaseDate";
			else if(UIUtil.isNotNullAndNotEmpty(strKey) && strKey.equals(TO_PROTECTED_ITEM_FROM_EXPORT_CONTROL_CLASS_NAME))
				strKey = "Export Control Class";
			else if(UIUtil.isNotNullAndNotEmpty(strKey) && strKey.equals(TO_PROTECTED_ITEM_FROM_IP_CONTROL_CLASS_NAME))
				strKey = "IP Control Class";
			
			if(strKey.contains("attribute") || strKey.contains(" ")) {
				strKey = strKey.replaceAll("attribute", "");
				strKey = strKey.replaceAll("\\[", "");
				strKey = strKey.replaceAll("\\]", "");
			}
			
			sb.append("<tbody>");
			sb.append("<tr>");
			sb.append("<th scope='row' style='background-color:#0032a0; text-align:center; vertical-align:middle; width:250px'><span style='font-size:14px'><span style='color:#ffffff'><span style='font-family:Arial,Helvetica,sans-serif'>"+strKey+"</span></span></span></th>");
			sb.append("<td style='text-align:center; vertical-align:middle'><span style='font-size:14px'><span style='font-family:Arial,Helvetica,sans-serif'>"+strValue+"</span></span></td>");
			sb.append("</tr>");
			sb.append("</tr>");
			sb.append("</thead>");
		}
		
		
		sb.append("</tbody>");	  
	}
	
}

public String getPackageId(Context context, String strTitle) throws Exception {
	JsonObjectBuilder output = Json.createObjectBuilder();
	
	StringList objectSelects = new StringList();
	objectSelects.add(KEY_PHYSICALID);
	MapList mlDocItem = DomainObject.findObjects(context, 
			"TDP_CollaborationPackage", 
            QUERY_WILDCARD, 
            QUERY_WILDCARD, 
            QUERY_WILDCARD, 
            VAULT_ESERVICE_PRODUCTION,
            "attribute[Title]=='"+strTitle+"'", 
            false, 
            objectSelects);
 
     String sId = EMPTY;
     if(mlDocItem!=null && !mlDocItem.isEmpty()) {
  	   Map hmDoc = (Map)mlDocItem.get(0);
  	   sId = (String)hmDoc.get(KEY_PHYSICALID);
  	   
  	   output.add(KEY_SUCCESS,sId);
     } else {
    	 output.add(KEY_ERROR,"Failed to get Package Object Id.");
     }
	
	return output.build().toString();
}


public String getPackageIdFromName(Context context, String strName) throws Exception {
	JsonObjectBuilder output = Json.createObjectBuilder();
	
	StringList objectSelects = new StringList();
	objectSelects.add(KEY_PHYSICALID);
	MapList mlDocItem = DomainObject.findObjects(context, 
			"TDP_CollaborationPackage", 
            QUERY_WILDCARD, 
            QUERY_WILDCARD, 
            QUERY_WILDCARD, 
            VAULT_ESERVICE_PRODUCTION,
            "name=='"+strName+"'",
            false, 
            objectSelects);
 
     String sId = EMPTY;
     if(mlDocItem!=null && !mlDocItem.isEmpty()) {
  	   Map hmDoc = (Map)mlDocItem.get(0);
  	   sId = (String)hmDoc.get(KEY_PHYSICALID);
  	   
  	   output.add(KEY_SUCCESS,sId);
     } else {
    	 output.add(KEY_ERROR,"Failed to get Package Object Id.");
     }
	
	return output.build().toString();
}

public String getPackageAttrAndManifestDerivedOutputId(Context context, String strId) throws Exception {
	JsonObjectBuilder output = Json.createObjectBuilder();
	
	DomainObject domDerivedObj = DomainObject.newInstance(context, strId);
	StringList objectSelects = new StringList();
	objectSelects.add(KEY_PHYSICALID);
	MapList mlDocItem = domDerivedObj.getRelatedObjects(context, // context
			REL_BOE_DERIVEDOUTPUT_RELATIONSHIP, // relPatern
			TYPE_DERIVEDOUTPUT_ENTITY, // typePattern
			objectSelects, // busSelects
			null, // relSelects
			false, //
			true, //
			(short) 1, //
			EMPTY,
			EMPTY, 
			0);
 
     String sId = EMPTY;
     if(mlDocItem!=null && !mlDocItem.isEmpty()) {
  	   Map hmDoc = (Map)mlDocItem.get(0);
  	   sId = (String)hmDoc.get(KEY_PHYSICALID);
  	   
  	   output.add(KEY_SUCCESS,sId);
     } else {
    	 output.add(KEY_ERROR,"Package Manifest DerivedOutput is not present to download files.");
     }
	
	return output.build().toString();
}


public String validateUploadedPartsZipFile(Context context, Map<String, String> mpParamMAP) throws Exception {
	JsonObjectBuilder output = Json.createObjectBuilder();
	if(mpParamMAP!=null && !mpParamMAP.isEmpty()) {
		counter = 0;
		String strFilePath = (String)mpParamMAP.get(FILE_PATH);
		String strFileName = (String)mpParamMAP.get(FILE_NAME);
		unzip(strFilePath+File.separator+strFileName, strFilePath);
		
      	List<File> lFileList = getListOfFilesFromFolder(strFilePath);
      	String otherFN = null;
      	if ((lFileList != null)&& (lFileList.size() > 0)) {
    		for (File fileOther : lFileList) {
    			otherFN = (String)fileOther.getName();
    			if(UIUtil.isNotNullAndNotEmpty(otherFN) && (otherFN.contains(".html") || otherFN.contains(XML_EXTENSION))) {
    				counter = counter + 1;
    			}
    		}
    		if(counter>0) {
    			output.add(KEY_SUCCESS,"Uploaded Zip file -"+strFileName+" has valid Export Reports file contents.");
    			strPartReportContents = KEY_SUCCESS;
    		}
    		else {
    			output.add(KEY_ERROR,"Uploaded Zip file -"+strFileName+" is not a valid Export Reports.");
    			strPartReportContents = KEY_ERROR;
    		}
      	}
	}
	return output.build().toString();
}

public String getPartsDerivedOutputFiles(Context context, String strId,String timeZonePref) throws Exception {
	
	JsonObjectBuilder output = Json.createObjectBuilder();
	JsonObjectBuilder outputTemp = null;
	JsonArrayBuilder jsonArrTemp = Json.createArrayBuilder();
	
	DomainObject domDerivedObj = DomainObject.newInstance(context, strId);
	StringList objectSelects = new StringList();

	objectSelects.add(OWNER);
	objectSelects.add(KEY_PHYSICALID);
	objectSelects.add(NAME);
	objectSelects.add(TYPE);
	objectSelects.add(REVISION);
	objectSelects.add(SELECT_DERIVEDOUTPUT_ENTITY_DERIVEDOUTPUT_STREAM_MANIFEST);
	
	MapList mlDocItem = domDerivedObj.getRelatedObjects(context, // context
			REL_BOE_DERIVEDOUTPUT_RELATIONSHIP, // relPatern
			TYPE_DERIVEDOUTPUT_ENTITY, // typePattern
			objectSelects, // busSelects
			null, // relSelects
			false, //
			true, //
			(short) 1, //
			EMPTY,
			EMPTY, 
			0);
 
     String sId = EMPTY;
     if(mlDocItem!=null && !mlDocItem.isEmpty()) {
  	   Map hmDoc = (Map)mlDocItem.get(0);
  	   sId = (String)hmDoc.get(KEY_PHYSICALID); 
     } 
	
	objectSelects.add("format.file.name");
	objectSelects.add("format.file.format");
	objectSelects.add("format.file.modified");
	objectSelects.add("format.file.size");
	
	if(UIUtil.isNotNullAndNotEmpty(sId)) {
		domDerivedObj = DomainObject.newInstance(context, sId);
		
		Map hmMapInfo = domDerivedObj.getInfo(context, objectSelects);
		
		StringList slFileName = null;
		StringList slFileFormat = null;
		StringList slFileModified = null;
		StringList slFileSize = null;
		String strUploadOptions = null;
		int slSize = 0;
		if(hmMapInfo!=null && !hmMapInfo.isEmpty()) {
			strUploadOptions = (String)hmMapInfo.get(SELECT_DERIVEDOUTPUT_ENTITY_DERIVEDOUTPUT_STREAM_MANIFEST);
			if(hmMapInfo.get("format.file.name") instanceof StringList) {
				slFileName = (StringList)hmMapInfo.get("format.file.name");
				slFileFormat = (StringList)hmMapInfo.get("format.file.format");
				slFileModified = (StringList)hmMapInfo.get("format.file.modified");
				
				
				
				slFileSize = (StringList)hmMapInfo.get("format.file.size");
				slSize = slFileName.size();
				for(int i=0;i<slSize;i++) {
					outputTemp = Json.createObjectBuilder();
					outputTemp.add("filename", (String)slFileName.getElement(i));
					
					if(UIUtil.isNotNullAndNotEmpty(strUploadOptions) && strUploadOptions.contains(ELYSIUM_FILE+(String)slFileName.getElement(i))) {
						outputTemp.add("fileFormat", (String)slFileFormat.getElement(i) +" From Elysium");
					} else {
						outputTemp.add("fileFormat", (String)slFileFormat.getElement(i));
					}
					outputTemp.add("fileModified", (String)getUserPerfLocaleTimeZone(context,(String)slFileModified.getElement(i),timeZonePref));
					outputTemp.add("fileSize", (String)slFileSize.getElement(i));
					outputTemp.add("fileSource", "DerivedOutput");
					outputTemp.add("autoName", (String)hmMapInfo.get(NAME));
					outputTemp.add("docRevision", (String)hmMapInfo.get(REVISION));
					outputTemp.add(ID, (String)hmMapInfo.get(KEY_PHYSICALID));
					jsonArrTemp.add(outputTemp);
				}
			} else {
				outputTemp = Json.createObjectBuilder();
				outputTemp.add(FILE_NAME, (String)hmMapInfo.get("format.file.name"));
				if(UIUtil.isNotNullAndNotEmpty(strUploadOptions) && strUploadOptions.contains(ELYSIUM_FILE+(String)hmMapInfo.get("format.file.format"))) {
					outputTemp.add("fileFormat", (String)hmMapInfo.get("format.file.format") +" From Elysium");
				} else {
					outputTemp.add("fileFormat", (String)hmMapInfo.get("format.file.format"));
				}
				outputTemp.add("fileModified", (String)getUserPerfLocaleTimeZone(context,(String)hmMapInfo.get("format.file.modified"),timeZonePref));
				outputTemp.add("fileSize", (String)hmMapInfo.get("format.file.size"));
				outputTemp.add("fileSource", "DerivedOutput");
				outputTemp.add("autoName", (String)hmMapInfo.get(NAME));
				outputTemp.add("docRevision", (String)hmMapInfo.get(REVISION));
				outputTemp.add(ID, (String)hmMapInfo.get(KEY_PHYSICALID));
				jsonArrTemp.add(outputTemp);
			}
			
		}
	}
	

	output.add(DATA,jsonArrTemp.build());
	output.add(KEY_SUCCESS,true);
	return output.build().toString();
}

public String updateModelManifestWithDataType(Context context, Map<String, String> mpParamMAP) throws Exception {
	JsonObjectBuilder output = Json.createObjectBuilder();
	ContextUtil.pushContext(context);
	String strPackageId = null;
	String strId = null;
	String strName = null;
	String strModelName = null;
	String strUpdate = null;
	Map hmMap = null;
	try {
		strPackageId = (String)mpParamMAP.get("packageId");
		strId = (String)mpParamMAP.get(ID);
		strName = (String)mpParamMAP.get(NAME);
		strModelName = (String)mpParamMAP.get("modelName");
		strUpdate = strId + "," + strName + "," + strModelName; 
		DomainObject domPackageObj = DomainObject.newInstance(context, strPackageId);
		String strAttrVal = (String)domPackageObj.getAttributeValue(context, "BOE_TDPModelManifestType");
		String strConsumingApp = (String)domPackageObj.getAttributeValue(context, "BOE_TDPConsumingApplication");
		
		if(UIUtil.isNotNullAndNotEmpty(strConsumingApp) && strConsumingApp.contains("-"))
			   strConsumingApp = strConsumingApp.replaceAll("-", " ");
		
		
		if(UIUtil.isNotNullAndNotEmpty(strAttrVal) && !strAttrVal.contains(strUpdate)) {
			strAttrVal += PIPE + strUpdate;
			domPackageObj.setAttributeValue(context, "BOE_TDPModelManifestType", strAttrVal);
			output.add(KEY_SUCCESS,true);
			output.add("msg","Updated Model Manifest - "+ strModelName + "  for the selected package contents - "+ strName+DOT);
		}
		else if(UIUtil.isNullOrEmpty(strAttrVal)) {
			strAttrVal = strUpdate;
			domPackageObj.setAttributeValue(context, "BOE_TDPModelManifestType", strAttrVal);
			output.add(KEY_SUCCESS,true);
			output.add("msg","Updated Model Manifest - "+ strModelName + "  for the selected package contents - "+ strName+DOT);
		} else {
			output.add(KEY_SUCCESS,true);
			output.add("msg","Updated Model Manifest -"+ strModelName + "  for the selected package contents - "+ strName+DOT);
		}
		
		DomainObject OOTBDO = DomainObject.newInstance(context, strId);
		String strDocFileName = null;
		StringList slDocFileName = null;
		Map hmDocMap = null;
		String strDocDesc = null;
		if(UIUtil.isNotNullAndNotEmpty(strName) && strName.contains("DOC-")) {
			strDocDesc = OOTBDO.getInfo(context, DomainConstants.SELECT_DESCRIPTION);
			hmDocMap = (Map)convertDocumentDescriptionValueToMap(strDocDesc, OOTBDO);
			strDocFileName = (String)hmDocMap.get(FILE_NAME);
			slDocFileName = FrameworkUtil.split(strDocFileName, DOT);
			strDocFileName = slDocFileName.elementAt(0);
			strConsumingApp = (String)hmDocMap.get(KEY_CONSUMING_APP);
		}
		
		Document ddpDoc = null;
		String strFileName = null;
		String jsonObjStr = null;
		String strFilePath = context.createWorkspace();
		
		DocumentBuilderFactory dbf = DocumentBuilderFactory.newInstance();
		dbf.setNamespaceAware(true);
		Document doc = dbf.newDocumentBuilder().newDocument();
		doc.setXmlStandalone(true);
		
		if(UIUtil.isNotNullAndNotEmpty(strModelName) && strModelName.equals("RequirementModel")) {
			createTDPRequirementModelManifest(doc, OOTBDO, context, strConsumingApp);
			strFileName = "RequirementsManifest_"+strDocFileName+XML_EXTENSION;
		}
		else if(UIUtil.isNotNullAndNotEmpty(strModelName) && strModelName.equals("ArchitectureModel")) {
			createTDPArchitecturalModelManifest(doc, OOTBDO, context, strConsumingApp);
			strFileName = "ArchitectureManifest_"+strDocFileName+XML_EXTENSION;
		}
		else if(UIUtil.isNotNullAndNotEmpty(strModelName) && strModelName.equals("BehavioralModel")) {
			createTDPBehavioralManifest(doc, OOTBDO, context, strConsumingApp);
			strFileName = "BehavioralManifest_"+strDocFileName+XML_EXTENSION;
		}
		else if(UIUtil.isNotNullAndNotEmpty(strModelName) && strModelName.equals("CADModel")) {
			jsonObjStr = createCADModelManifest(OOTBDO, context, domPackageObj, strFilePath,strName);
		}
		
		
        if(UIUtil.isNotNullAndNotEmpty(strName) && strName.contains("DOC-")) {
        	
        	StringBuilder sb = new StringBuilder();
        	
            File outputFile = new File(strFilePath+FORWARD_SLASH+strFileName);
            writeXml(doc, outputFile);
            System.out.println(strFileName+" written to: " + outputFile.getAbsolutePath());
        	
        	StringList objectSelects = new StringList();
        	objectSelects.add(KEY_PHYSICALID);
            objectSelects.add(NAME);
            objectSelects.add(REVISION);
            objectSelects.add(OWNER);
            objectSelects.add(ORIGINATED);
            objectSelects.add(ORGANIZATION);
            objectSelects.add(PROJECT);
            objectSelects.add(DESCRIPTION);
            objectSelects.add(CURRENT);
            objectSelects.add(SELECT_ATTRIBUTE_TITLE);
            objectSelects.add(CURRENT_DOT_ACTUAL);
            objectSelects.add(STATE_RELEASED_ACTUAL_STR);
            objectSelects.add(STATE_RELEASED_ACTUAL);
            objectSelects.add(STATE_FROZEN_ACTUAL);
            objectSelects.add(STATE_FROZEN_ACTUAL_STR);
            objectSelects.add(TO_PROTECTED_ITEM_FROM_EXPORT_CONTROL_CLASS_NAME);
            objectSelects.add(TO_PROTECTED_ITEM_FROM_IP_CONTROL_CLASS_NAME);
            objectSelects.add(SELECT_BOE_TDP_CONSUMING_APPLICATION);
            objectSelects.add(SELECT_BOE_TDP_RECEIVING_ORGANIZATION_NAME);
            
            objectSelects.addAll(busSelectManifest());
            
            StringList relSelects = new StringList();
            relSelects.add(SELECT_TDP_PACKAGE_CONTENT_CONFIRMED_ON_IP_CLASSES);
            relSelects.add(SELECT_TDP_PACKAGE_CONTENT_ALLOW_TO_PUBLISH);
            
            relSelects.addAll(relSelect());
            
            MapList mlChildItem = null;
            
            hmMap = domPackageObj.getInfo(context, objectSelects);
            if(hmMap.get(TO_PROTECTED_ITEM_FROM_EXPORT_CONTROL_CLASS_NAME)!=null)
            	hmMap.put(EXPORT_CONTROL, hmMap.get(TO_PROTECTED_ITEM_FROM_EXPORT_CONTROL_CLASS_NAME).toString());
            else
            	hmMap.put(EXPORT_CONTROL, EAR99_OR_AT_ONLY);
            
            if(hmMap.get(TO_PROTECTED_ITEM_FROM_IP_CONTROL_CLASS_NAME)!=null)
            	hmMap.put(COPYRIGHT, hmMap.get(TO_PROTECTED_ITEM_FROM_IP_CONTROL_CLASS_NAME).toString());
            else
            	hmMap.put(COPYRIGHT, BOEING_PROPRIETARY);
            
            hmMap.put(LICENSE, JAXA);
            hmMap.put(VERSION_ID, hmMap.get(REVISION));
            hmMap.put(CREATION_DATE_FORMAT, MM_DD_YYYY);
            hmMap.put(RELEASE_DATE_FORMAT, MM_DD_YYYY);
            hmMap.put(APPROVAL_DATE_FORMAT, MM_DD_YYYY);
            hmMap.put(DEV_OS, UNIX);
            hmMap.put(DEV_TOOL, _3DX_PLM);
        	
        	
        	objectSelects.add(FROM_BOE_DERIVED_OUTPUT_RELATIONSHIP_TO_PHYSICAL_ID);
        	
        	mlChildItem = domPackageObj.getRelatedObjects(context, // context
        			REL_PACKAGE_CONTENT, // relPatern
        			"Document", // typePattern
        			objectSelects, // busSelects
        			relSelects, // relSelects
        			false, //
        			true, //
        			(short) 0, //
        			EMPTY,
        			EMPTY, 
        			0);
        	
        	File file = null;
        	String htmlFile = strModelName.replace("Model", "Manifest");
        	if(mlChildItem!=null) {
	        	sb = writeHTMLContent(context,domPackageObj,hmMap,mlChildItem,strFilePath,null,htmlFile);
        		file = new File(strFilePath+FORWARD_SLASH+htmlFile+".html");
        	
				try (BufferedWriter writer = new BufferedWriter(new FileWriter(file))) {
				    writer.append(sb);
				}
	        }
        	
        	StringList objectSelectsDerived = new StringList();
        	objectSelectsDerived.add(KEY_PHYSICALID);
        	objectSelectsDerived.add("format.file.name");
        	objectSelectsDerived.add("format.file.format");
            
            StringList relSelectsDerived = new StringList();
            relSelectsDerived.add(DomainConstants.SELECT_RELATIONSHIP_ID);
            
            // getting the system date
            Date date = new Date();
              
            // getting the object of the Timestamp class
            Timestamp ts = new Timestamp(date.getTime());
            
            SimpleDateFormat formatter  = new SimpleDateFormat("yyyy-MM-dd'T'HHmmss'Z'");
            String sFileNameTemp = null;
            
            
        	if(((String)hmMap.get(NAME)).contains(CONSTANT_PUB))
        		sFileNameTemp = BOEING_81205_PREFIX+(String)hmMap.get(SELECT_ATTRIBUTE_TITLE)+STR_UNDERSCORE+formatter.format(ts);
            else
            	sFileNameTemp = BOEING_81205_PREFIX+(String)hmMap.get(SELECT_ATTRIBUTE_TITLE)+STR_UNDERSCORE+formatter.format(ts);
        	
        	DomainObject domDerivedObj = null;
        	String strUser = context.getUser();
   		 	
            MapList mlDocItem = domPackageObj.getRelatedObjects(context, // context
   					REL_BOE_DERIVEDOUTPUT_RELATIONSHIP, // relPatern
   					TYPE_DERIVEDOUTPUT_ENTITY, // typePattern
   					objectSelectsDerived, // busSelects
   					relSelectsDerived, // relSelects
   					false, //
   					true, //
   					(short) 1, //
   					EMPTY,
   					EMPTY, 
   					0);
            
            String sId = null;
            String sFName = null;
            String sFFormat = null;
            if(mlDocItem!=null && !mlDocItem.isEmpty()) {
           	 Map hmDoc = (Map)mlDocItem.get(0);
           	 
           	 sId = (String)hmDoc.get(KEY_PHYSICALID);
           	 sFName = (String)hmDoc.get("format.file.name");
           	 sFFormat = (String)hmDoc.get("format.file.format");
           	 domDerivedObj = DomainObject.newInstance(context, sId);
           	 if(UIUtil.isNotNullAndNotEmpty(sFName) && UIUtil.isNotNullAndNotEmpty(sFFormat)) {
           		 
           		 
           		File directory = new File(strFilePath+File.separator+"OtherModelFiles");
           	    // Explicit check before creating
           	    if (!directory.exists()) {
           	        // mkdirs() creates the directory and any missing parent paths
           	        boolean success = directory.mkdirs(); 
           	        if (success) {
           	        	System.out.println("Directory : "+strFilePath);
           	            System.out.println("Directory created successfully.");
           	        } else {
           	        	System.out.println("Directory : "+strFilePath);
           	            System.out.println("Failed to create directory.");
           	        }
           	    } else {
           	    	System.out.println("Directory : "+strFilePath);
           	        System.out.println("Directory already exists.");
           	    }
           		 
	       		 domDerivedObj.checkoutFile(context, false, sFFormat, sFName, strFilePath+File.separator+"OtherModelFiles");
	           	 unzipFile(sFName,strFilePath+File.separator+"OtherModelFiles");
	           	 File fzip = new File(strFilePath+File.separator+"OtherModelFiles"+File.separator+sFName);
	           	 if(fzip!=null && fzip.exists())
	           	 {
	           		fzip.delete();
	           	 }
	           	 
	           	List<File> lFileList = getListOfFilesFromFolder(strFilePath+File.separator+"OtherModelFiles");
	           	String otherFN = null;
	           	if ((lFileList != null)&& (lFileList.size() > 0)) {
	        		for (File fileOther : lFileList) {
	        			otherFN = (String)fileOther.getName();
	        			 if(fileOther!=null && fileOther.exists() && (otherFN.contains(htmlFile+".html") || otherFN.contains(strDocFileName)))
		   	           	 {
	        				fileOther.delete();
	        				System.out.println("Deleted File : "+otherFN);
		   	           	 } else {
		   	           		 
			   	           	  // Define the path to the source file inside the subdirectory
			   	              Path sourcePath = Path.of(fileOther.getAbsolutePath());
	
			   	              // Dynamically resolve the parent directory of the file's current folder
			   	              Path targetFolder = Path.of(strFilePath);
	
			   	              // Resolve the final destination path including the file name
			   	              Path destinationPath = targetFolder.resolve(sourcePath.getFileName());
	
			   	              try {
			   	                  // Move the file. ATOMIC_MOVE ensures the operation is atomic if supported.
			   	                  // REPLACE_EXISTING overwrites the file if it already exists in the parent directory.
			   	                  Files.move(sourcePath, destinationPath, 
			   	                             StandardCopyOption.ATOMIC_MOVE, 
			   	                             StandardCopyOption.REPLACE_EXISTING);
			   	                  
			   	                  System.out.println("File moved successfully to: " + destinationPath.toAbsolutePath());
			   	                  
			   	              } catch (IOException e) {
			   	                  System.err.println("Failed to move the file: " + e.getMessage());
			   	                  e.printStackTrace();
			   	              }
		   	           	 }
	        			
	        		}
	           	}
	           	
	           	File fOtherFolder = new File(strFilePath+File.separator+"OtherModelFiles");
	            if(fOtherFolder!=null && fOtherFolder.exists() && fOtherFolder.isDirectory())
  	           	{
	            	fOtherFolder.delete();
  	           	}
	           	
           	 }
           	 
           	 String sFileZipName = prepaireZipFile(context,strFilePath, hmMap,sFileNameTemp,false);
           	 //zipFilePath+PIPE+sFileName
           	 StringList slZipPath = FrameworkUtil.split(sFileZipName, PIPE);
           	 
           	 domDerivedObj.checkinFile(context, true, false, EMPTY, "Output", slZipPath.get(1), slZipPath.get(0));
           	 
           	 
           	 
            } else {
            	
           	 sId = createObject(context,TYPE_DERIVEDOUTPUT_ENTITY,(String)hmMap.get(NAME)+STR_UNDERSCORE+(String)hmMap.get(REVISION),REV_DERIVEDOUTPUT,VPLM_PRIVATE,domPackageObj);
           	 
           	 domDerivedObj = DomainObject.newInstance(context, sId);
           	 String sFileZipName = prepaireZipFile(context,strFilePath, hmMap, sFileNameTemp,false);
           	 //zipFilePath+PIPE+sFileName
           	 StringList slZipPath = FrameworkUtil.split(sFileZipName, PIPE);
           	 domDerivedObj.checkinFile(context, true, false, EMPTY, "Output", slZipPath.get(1), slZipPath.get(0));
           	 domDerivedObj.setOwner(context, strUser);
           	 
            }
            ContextUtil.popContext(context);
			output.add("modelManifest","Sucessfully generated Model Manifest file for Package - "+(String)hmMap.get(NAME)+" as derived output.");
            
	    	deleteFileAndFolder(strFilePath);
        } else {
        	
        	StringList objectSelects = new StringList();
        	objectSelects.add(KEY_PHYSICALID);
            objectSelects.add(NAME);
            objectSelects.add(REVISION);
            objectSelects.add(OWNER);
            objectSelects.add(ORIGINATED);
            objectSelects.add(ORGANIZATION);
            objectSelects.add(PROJECT);
            objectSelects.add(DESCRIPTION);
            objectSelects.add(CURRENT);
            objectSelects.add(SELECT_ATTRIBUTE_TITLE);
            objectSelects.add(CURRENT_DOT_ACTUAL);
            objectSelects.add(STATE_RELEASED_ACTUAL_STR);
            objectSelects.add(STATE_RELEASED_ACTUAL);
            objectSelects.add(STATE_FROZEN_ACTUAL);
            objectSelects.add(STATE_FROZEN_ACTUAL_STR);
            objectSelects.add(TO_PROTECTED_ITEM_FROM_EXPORT_CONTROL_CLASS_NAME);
            objectSelects.add(TO_PROTECTED_ITEM_FROM_IP_CONTROL_CLASS_NAME);
            objectSelects.add(SELECT_BOE_TDP_CONSUMING_APPLICATION);
            objectSelects.add(SELECT_BOE_TDP_RECEIVING_ORGANIZATION_NAME);
            
            objectSelects.addAll(busSelectManifest());
            
            StringList relSelects = new StringList();
            relSelects.add(SELECT_TDP_PACKAGE_CONTENT_CONFIRMED_ON_IP_CLASSES);
            relSelects.add(SELECT_TDP_PACKAGE_CONTENT_ALLOW_TO_PUBLISH);
            
            relSelects.addAll(relSelect());
            
            MapList mlChildItem = null;
            
            hmMap = domPackageObj.getInfo(context, objectSelects);
            
        	JsonReader reader = Json.createReader(new StringReader(jsonObjStr));
            JsonObject jsonObject = reader.readObject();
            reader.close();

            if(jsonObject.containsKey(KEY_SUCCESS)) {
            	output.add("modelManifest","Sucessfully generated Model Manifest file for Package - "+(String)hmMap.get(NAME)+" as derived output.");
            } else {
            	output.remove(KEY_SUCCESS);
        		output.add(KEY_ERROR,true);
        		output.add("msgError","Failed to updated Model Manifest - "+ strModelName + "  for the selected package contents - "+ strName+DOT);
        		output.add("modelManifestError","Failed to generat Model Manifest file for Package - "+(String)hmMap.get(NAME)+" as derived output.");
            }
		}
		
	} catch (Exception e) {
		e.printStackTrace();
		output.remove(KEY_SUCCESS);
		output.add(KEY_ERROR,true);
		output.add("msgError","Failed to updated Model Manifest - "+ strModelName + "  for the selected package contents - "+ strName+DOT);
		output.add("modelManifestError","Failed to generat Model Manifest file for Package - "+(String)hmMap.get(NAME)+" as derived output.");
	}
	return output.build().toString();
}

private String createCADModelManifest(DomainObject OOTBDO, Context context, DomainObject domPackageObj, String strFilePath, String strPartName) throws Exception {
	
	DocumentBuilderFactory dbf = DocumentBuilderFactory.newInstance();
	dbf.setNamespaceAware(true);
	Document doc = dbf.newDocumentBuilder().newDocument();
	doc.setXmlStandalone(true);
	
	Element rootElement = doc.createElement("CADManifest");
	rootElement.setAttribute("xmlns", "http://www.mossec.org/manifests/1.0");
	rootElement.setAttribute("xmlns:xsi", "http://www.w3.org/2001/XMLSchema-instance");
	rootElement.setAttribute("xsi:schemaLocation", "http://www.mossec.org/manifests/1.0 schema.xsds");
	
	String strWhereQuery = null;
	MapList mlData = null;
	
	StringList objectSelects = new StringList();
	objectSelects.add(KEY_PHYSICALID);
    objectSelects.add(NAME);
    objectSelects.add(REVISION);
    objectSelects.add(OWNER);
    objectSelects.add(ORIGINATED);
    objectSelects.add(ORGANIZATION);
    objectSelects.add(PROJECT);
    objectSelects.add(DESCRIPTION);
    objectSelects.add(CURRENT);
    objectSelects.add(SELECT_ATTRIBUTE_TITLE);
    objectSelects.add(CURRENT_DOT_ACTUAL);
    objectSelects.add(STATE_RELEASED_ACTUAL_STR);
    objectSelects.add(STATE_RELEASED_ACTUAL);
    objectSelects.add(STATE_FROZEN_ACTUAL);
    objectSelects.add(STATE_FROZEN_ACTUAL_STR);
    objectSelects.add(TO_PROTECTED_ITEM_FROM_EXPORT_CONTROL_CLASS_NAME);
    objectSelects.add(TO_PROTECTED_ITEM_FROM_IP_CONTROL_CLASS_NAME);
    objectSelects.add(SELECT_BOE_TDP_CONSUMING_APPLICATION);
    objectSelects.add(SELECT_BOE_TDP_RECEIVING_ORGANIZATION_NAME);
    objectSelects.add(TO_TDP_PACKAGE_PUBLICATION_FROM_ATTRIBUTE_BOE_TDP_MODEL_MANIFEST_TYPE);
    objectSelects.add(SELECT_BOE_TDP_MODEL_MANIFEST_TYPE);
    
    objectSelects.addAll(busSelectManifest());
    
    StringList relSelects = new StringList();
    relSelects.add(SELECT_TDP_PACKAGE_CONTENT_CONFIRMED_ON_IP_CLASSES);
    relSelects.add(SELECT_TDP_PACKAGE_CONTENT_ALLOW_TO_PUBLISH);
    
    relSelects.addAll(relSelect());
    
    MapList mlChildItem = null;
    
    Map hmMap = domPackageObj.getInfo(context, objectSelects);
    if(hmMap.get(TO_PROTECTED_ITEM_FROM_EXPORT_CONTROL_CLASS_NAME)!=null)
    	hmMap.put(EXPORT_CONTROL, hmMap.get(TO_PROTECTED_ITEM_FROM_EXPORT_CONTROL_CLASS_NAME).toString());
    else
    	hmMap.put(EXPORT_CONTROL, EAR99_OR_AT_ONLY);
    
    if(hmMap.get(TO_PROTECTED_ITEM_FROM_IP_CONTROL_CLASS_NAME)!=null)
    	hmMap.put(COPYRIGHT, hmMap.get(TO_PROTECTED_ITEM_FROM_IP_CONTROL_CLASS_NAME).toString());
    else
    	hmMap.put(COPYRIGHT, BOEING_PROPRIETARY);
    
    hmMap.put(LICENSE, JAXA);
    hmMap.put(VERSION_ID, hmMap.get(REVISION));
    hmMap.put(CREATION_DATE_FORMAT, MM_DD_YYYY);
    hmMap.put(RELEASE_DATE_FORMAT, MM_DD_YYYY);
    hmMap.put(APPROVAL_DATE_FORMAT, MM_DD_YYYY);
    hmMap.put(DEV_OS, UNIX);
    hmMap.put(DEV_TOOL, _3DX_PLM);
	
	
	objectSelects.add(FROM_BOE_DERIVED_OUTPUT_RELATIONSHIP_TO_PHYSICAL_ID);
	
	
	mlChildItem = domPackageObj.getRelatedObjects(context, // context
			REL_PACKAGE_CONTENT, // relPatern
			"VPMReference", // typePattern
			objectSelects, // busSelects
			relSelects, // relSelects
			false, //
			true, //
			(short) 0, //
			EMPTY,
			EMPTY, 
			0);
			
	
	ContextUtil.popContext(context)	;		
	String jsonObjStr = generateCADModelManifestFileAndCheckinToDerivedOutput(context,domPackageObj,hmMap,mlChildItem,strFilePath,strPartName).toString();
		
	deleteFileAndFolder(strFilePath);
	
	return jsonObjStr;
}

private void createTDPArchitecturalModelManifest(Document doc, DomainObject OOTBDO, Context context, String strConsumingApp) throws Exception {
	
	// Root: <tdp:ArchitecturalModelManifest>
	Element root = doc.createElement("tdp:ArchitecturalModelManifest");
	root.setAttribute("xmlns:xs", "http://www.w3.org/2001/XMLSchema");
	root.setAttribute("xmlns:tdp", "http://www.mossec.org/manifests/1.0");
	root.setAttribute("xmlns:xsi", "http://www.w3.org/2001/XMLSchema-instance");
	root.setAttribute("xsi:schemaLocation", "http://www.mossec.org/manifests/1.0 ModelManifest.xsd");
	 
	StringList objectSelects = new StringList();
	objectSelects.add(KEY_PHYSICALID);
    objectSelects.add(NAME);
    objectSelects.add(REVISION);
    objectSelects.add(OWNER);
    objectSelects.add(ORIGINATED);
    objectSelects.add(ORGANIZATION);
    objectSelects.add(PROJECT);
    objectSelects.add(DESCRIPTION);
    objectSelects.add(CURRENT);
    objectSelects.add(SELECT_ATTRIBUTE_TITLE);
    objectSelects.add(CURRENT_DOT_ACTUAL);
    objectSelects.add(STATE_RELEASED_ACTUAL_STR);
    objectSelects.add(STATE_RELEASED_ACTUAL);
    objectSelects.add(STATE_FROZEN_ACTUAL);
    objectSelects.add(STATE_FROZEN_ACTUAL_STR);
    
    Map hmMap = OOTBDO.getInfo(context, objectSelects);
	 
	 Element modelPart = doc.createElement("GeneralPLMInfo");
     
	 root.appendChild(modelPart);
     //GTC_GDA
	 hmMap.put(EXPORT_CONTROL, EAR99_OR_AT_ONLY);
	 hmMap.put(COPYRIGHT, BOEING_PROPRIETARY);
	 hmMap.put(LICENSE, "Boeing License");
	 hmMap.put(SELECT_TDP_EXPORT_FORMATS, TYPE_MDZIP);
     appendExportControl(doc,hmMap,modelPart);
     appendIP(doc,hmMap,modelPart);
     appendObjectID(doc,hmMap,modelPart);
     
     Element elemTemp = doc.createElement("Special");
     Element elemTemp1 = doc.createElement("SecurityLevel");
     elemTemp1.setTextContent("Other");
     elemTemp.appendChild(elemTemp1);
     Element elemTemp2 = doc.createElement("ContractNumber");
     elemTemp2.setTextContent("Contract Number 81205");
     elemTemp.appendChild(elemTemp2);
	 modelPart.appendChild(elemTemp);
     
     appendRAA(context,doc,hmMap,modelPart);
     
     Element elemVersion = doc.createElement("Version");
	 Element elemTempVersion = doc.createElement("VersionID");
	 elemTempVersion.setTextContent("1.0");
	 elemVersion.appendChild(elemTempVersion);
	 modelPart.appendChild(elemVersion);
     appendDate(doc,hmMap,modelPart);
     
     Element modelIntegrationAndExecution = doc.createElement("IntegrationAndExecution");
     root.appendChild(modelIntegrationAndExecution);
     
     Element elemOriginalDevEnvironment = doc.createElement("OriginalDevEnvironment");
		
	Element elemDevOS = doc.createElement("DevOS");
	elemDevOS.setTextContent("Windows 11");
	elemOriginalDevEnvironment.appendChild(elemDevOS);
	 
	Element elemDevTool = doc.createElement("DevTool");
	elemDevTool.setTextContent("Catia Magic");
	elemOriginalDevEnvironment.appendChild(elemDevTool);
	 
	Element elemDevLanguage = doc.createElement("DevLanguage");
	elemDevLanguage.setTextContent("English");
	elemOriginalDevEnvironment.appendChild(elemDevLanguage);
	modelIntegrationAndExecution.appendChild(elemOriginalDevEnvironment);
    
	Element elemConsumer = doc.createElement("Consumer");
	modelIntegrationAndExecution.appendChild(elemConsumer);
    Element elemConsumingApplication = doc.createElement("ConsumingApplication");
    if(UIUtil.isNotNullAndNotEmpty(strConsumingApp) && strConsumingApp.contains("-"))
		   strConsumingApp = strConsumingApp.replaceAll("-", " ");
    
    elemConsumingApplication.setTextContent(strConsumingApp);
    elemConsumer.appendChild(elemConsumingApplication);
    
     appendExecutionType(doc,hmMap,modelIntegrationAndExecution);
     appendModelVerificationAndValidationQualityInfo(doc,hmMap,root);
     
     doc.appendChild(root);
}

private void createTDPRequirementModelManifest(Document doc, DomainObject OOTBDO, Context context, String strConsumingApp) throws Exception {
	
	// Root: <tdp:RequirementModelManifest>
	Element root = doc.createElement("tdp:RequirementModelManifest");
	root.setAttribute("xmlns:xs", "http://www.w3.org/2001/XMLSchema");
	root.setAttribute("xmlns:tdp", "http://www.mossec.org/manifests/1.0");
	root.setAttribute("xmlns:xsi", "http://www.w3.org/2001/XMLSchema-instance");
	root.setAttribute("xsi:schemaLocation", "http://www.mossec.org/manifests/1.0 ModelManifest.xsd");
	
	 
		StringList objectSelects = new StringList();
		objectSelects.add(KEY_PHYSICALID);
	   objectSelects.add(NAME);
	   objectSelects.add(REVISION);
	   objectSelects.add(OWNER);
	   objectSelects.add(ORIGINATED);
	   objectSelects.add(ORGANIZATION);
	   objectSelects.add(PROJECT);
	   objectSelects.add(DESCRIPTION);
	   objectSelects.add(CURRENT);
	   objectSelects.add(SELECT_ATTRIBUTE_TITLE);
	   objectSelects.add(CURRENT_DOT_ACTUAL);
	   objectSelects.add(STATE_RELEASED_ACTUAL_STR);
	   objectSelects.add(STATE_RELEASED_ACTUAL);
	   objectSelects.add(STATE_FROZEN_ACTUAL);
	   objectSelects.add(STATE_FROZEN_ACTUAL_STR);
	   
	   Map hmMap = OOTBDO.getInfo(context, objectSelects);
		 
		 Element modelPart = doc.createElement("GeneralPLMInfo");
	    
		 root.appendChild(modelPart);
	    //GTC_GDA
		 hmMap.put(EXPORT_CONTROL, EAR99_OR_AT_ONLY);
		 hmMap.put(COPYRIGHT, BOEING_PROPRIETARY);
		 hmMap.put(LICENSE, "Boeing License");
		 hmMap.put(SELECT_TDP_EXPORT_FORMATS, TYPE_MDZIP);
	    appendExportControl(doc,hmMap,modelPart);
	    appendIP(doc,hmMap,modelPart);
	    appendObjectID(doc,hmMap,modelPart);
	    
	    Element elemTemp = doc.createElement("Special");
	    Element elemTemp1 = doc.createElement("SecurityLevel");
	    elemTemp1.setTextContent("Other");
	    elemTemp.appendChild(elemTemp1);
	    Element elemTemp2 = doc.createElement("ContractNumber");
	    elemTemp2.setTextContent("Contract Number 81205");
	    elemTemp.appendChild(elemTemp2);
		 modelPart.appendChild(elemTemp);
	    
	    appendRAA(context,doc,hmMap,modelPart);
	    
	    Element elemVersion = doc.createElement("Version");
		 Element elemTempVersion = doc.createElement("VersionID");
		 elemTempVersion.setTextContent("1.0");
		 elemVersion.appendChild(elemTempVersion);
		 modelPart.appendChild(elemVersion);
	    appendDate(doc,hmMap,modelPart);
	    
	    Element modelIntegrationAndExecution = doc.createElement("IntegrationAndExecution");
	    root.appendChild(modelIntegrationAndExecution);
	    
	    Element elemOriginalDevEnvironment = doc.createElement("OriginalDevEnvironment");
			
		Element elemDevOS = doc.createElement("DevOS");
		elemDevOS.setTextContent("Windows 11");
		elemOriginalDevEnvironment.appendChild(elemDevOS);
		 
		Element elemDevTool = doc.createElement("DevTool");
		elemDevTool.setTextContent("Catia Magic");
		elemOriginalDevEnvironment.appendChild(elemDevTool);
		 
		Element elemDevLanguage = doc.createElement("DevLanguage");
		elemDevLanguage.setTextContent("English");
		elemOriginalDevEnvironment.appendChild(elemDevLanguage);
		modelIntegrationAndExecution.appendChild(elemOriginalDevEnvironment);
	   
		Element elemConsumer = doc.createElement("Consumer");
		modelIntegrationAndExecution.appendChild(elemConsumer);
	   Element elemConsumingApplication = doc.createElement("ConsumingApplication");
	   if(UIUtil.isNotNullAndNotEmpty(strConsumingApp) && strConsumingApp.contains("-"))
		   strConsumingApp = strConsumingApp.replaceAll("-", " ");
	   
	   elemConsumingApplication.setTextContent(strConsumingApp);
	   elemConsumer.appendChild(elemConsumingApplication);
	   
	    appendExecutionType(doc,hmMap,modelIntegrationAndExecution);
	    appendRequirementsVerificationAndValidationQualityInfo(doc,hmMap,root);
	    
	    doc.appendChild(root);
}

private void createTDPBehavioralManifest (Document doc, DomainObject OOTBDO, Context context, String strConsumingApp) throws Exception {
	
	// Root: <tdp:BehavioralManifest>
	Element root = doc.createElement("tdp:BehavioralManifest");
	root.setAttribute("xmlns:xs", "http://www.w3.org/2001/XMLSchema");
	root.setAttribute("xmlns:tdp", "http://www.mossec.org/manifests/1.0");
	root.setAttribute("xmlns:xsi", "http://www.w3.org/2001/XMLSchema-instance");
	root.setAttribute("xsi:schemaLocation", "http://www.mossec.org/manifests/1.0 ModelManifest.xsd");
	
	 
	StringList objectSelects = new StringList();
	objectSelects.add(KEY_PHYSICALID);
  objectSelects.add(NAME);
  objectSelects.add(REVISION);
  objectSelects.add(OWNER);
  objectSelects.add(ORIGINATED);
  objectSelects.add(ORGANIZATION);
  objectSelects.add(PROJECT);
  objectSelects.add(DESCRIPTION);
  objectSelects.add(CURRENT);
  objectSelects.add(SELECT_ATTRIBUTE_TITLE);
  objectSelects.add(CURRENT_DOT_ACTUAL);
  objectSelects.add(STATE_RELEASED_ACTUAL_STR);
  objectSelects.add(STATE_RELEASED_ACTUAL);
  objectSelects.add(STATE_FROZEN_ACTUAL);
  objectSelects.add(STATE_FROZEN_ACTUAL_STR);
  
  Map hmMap = OOTBDO.getInfo(context, objectSelects);
	 
	 Element modelPart = doc.createElement("GeneralPLMInfo");
   
	 root.appendChild(modelPart);
   //GTC_GDA
	 hmMap.put(EXPORT_CONTROL, EAR99_OR_AT_ONLY);
	 hmMap.put(COPYRIGHT, BOEING_PROPRIETARY);
	 hmMap.put(LICENSE, "Boeing License");
	 hmMap.put(SELECT_TDP_EXPORT_FORMATS, TYPE_MDZIP);
   appendExportControl(doc,hmMap,modelPart);
   appendIP(doc,hmMap,modelPart);
   appendObjectID(doc,hmMap,modelPart);
   
   Element elemTemp = doc.createElement("Special");
   Element elemTemp1 = doc.createElement("SecurityLevel");
   elemTemp1.setTextContent("Other");
   elemTemp.appendChild(elemTemp1);
   Element elemTemp2 = doc.createElement("ContractNumber");
   elemTemp2.setTextContent("Contract Number 81205");
   elemTemp.appendChild(elemTemp2);
	 modelPart.appendChild(elemTemp);
   
   appendRAA(context,doc,hmMap,modelPart);
   
   Element elemVersion = doc.createElement("Version");
	 Element elemTempVersion = doc.createElement("VersionID");
	 elemTempVersion.setTextContent("1.0");
	 elemVersion.appendChild(elemTempVersion);
	 modelPart.appendChild(elemVersion);
   appendDate(doc,hmMap,modelPart);
   
   Element modelIntegrationAndExecution = doc.createElement("IntegrationAndExecution");
   root.appendChild(modelIntegrationAndExecution);
   
   Element elemOriginalDevEnvironment = doc.createElement("OriginalDevEnvironment");
		
	Element elemDevOS = doc.createElement("DevOS");
	elemDevOS.setTextContent("Windows 11");
	elemOriginalDevEnvironment.appendChild(elemDevOS);
	 
	Element elemDevTool = doc.createElement("DevTool");
	elemDevTool.setTextContent("Catia Magic");
	elemOriginalDevEnvironment.appendChild(elemDevTool);
	 
	Element elemDevLanguage = doc.createElement("DevLanguage");
	elemDevLanguage.setTextContent("English");
	elemOriginalDevEnvironment.appendChild(elemDevLanguage);
	modelIntegrationAndExecution.appendChild(elemOriginalDevEnvironment);
  
	Element elemConsumer = doc.createElement("Consumer");
	modelIntegrationAndExecution.appendChild(elemConsumer);
   Element elemConsumingApplication = doc.createElement("ConsumingApplication");
   if(UIUtil.isNotNullAndNotEmpty(strConsumingApp) && strConsumingApp.contains("-"))
	   strConsumingApp = strConsumingApp.replaceAll("-", " ");
  
  elemConsumingApplication.setTextContent(strConsumingApp);
  elemConsumer.appendChild(elemConsumingApplication);
   appendExecutionType(doc,hmMap,modelIntegrationAndExecution);
   
   
   Element elemPhysicsContentAndUsage = doc.createElement("PhysicsContentAndUsage");
   root.appendChild(elemPhysicsContentAndUsage);
   appendPhysicsContentAndUsage(doc,hmMap,elemPhysicsContentAndUsage);
   
   appendModelVerificationAndValidation(doc,hmMap,root);
   
   doc.appendChild(root);
}

public String submitForAutoImport(Context context, String strId, String strtimeZonePref) throws Exception {
	JsonObjectBuilder output = Json.createObjectBuilder();
	JsonArrayBuilder jsonArr = Json.createArrayBuilder();
	Map hmMap = null;
	MapList mlData = new MapList();
	StringList slAttr = new StringList();
    slAttr.add(TYPE);
    slAttr.add(KEY_PHYSICALID);
    slAttr.add(NAME);
    slAttr.add(REVISION);
    slAttr.add(CURRENT);
    slAttr.add(OWNER);
    slAttr.add(ORGANIZATION);
    slAttr.add(ORIGINATED);
    slAttr.add(SELECT_ATTRIBUTE_TITLE);
    slAttr.add("attribute[BOE_DDPImportFileName]");
    slAttr.add("attribute[BOE_DDPSourceFileNames]");
    slAttr.add("attribute[BOE_DDPManifestFileNames]");
    slAttr.add("attribute[BOE_DDPImportProject]");
    slAttr.add("attribute[BOE_ConsumingApplication]");
    slAttr.add("attribute[BOE_DDPSenderOrganization]");
    slAttr.add("attribute[BOE_DDPSenderOrganizationNumber]");
    slAttr.add("attribute[BOE_DDPImportStatus]");
    slAttr.add("attribute[BOE_Imported3DXMLPartName]");
    slAttr.add("from[Reference Document].to.id");
    slAttr.add("attribute[BOE_MDZipDocName]");
    slAttr.add("attribute[Resolution Recommendation]");
	
	
	DomainObject domImportObj = DomainObject.newInstance(context, strId);
	String strOwner = domImportObj.getInfo(context, OWNER);
	String hasAccess = checkUserHasAccess(context,strId,strOwner);
	if(UIUtil.isNotNullAndNotEmpty(hasAccess) && hasAccess.equals(STR_TRUE)) {
		
		String strSourceFileName = (String)domImportObj.getAttributeValue(context, "BOE_DDPSourceFileNames"); 
		
		String strDate = null;
		if(UIUtil.isNotNullAndNotEmpty(strSourceFileName) && strSourceFileName.contains(EXT_SMALL_3DXML)) {
			domImportObj.setAttributeValue(context, "BOE_DDPImportStatus", "SubmitForImport-3DXML");
			output.add(KEY_SUCCESS,"Submitted for auto import of 3dxml source file - "+strSourceFileName);
			hmMap = (Map)domImportObj.getInfo(context, slAttr);
			
			strDate = (String)hmMap.get(ORIGINATED);
		  	if(UIUtil.isNotNullAndNotEmpty(strDate)) {
	  		  strDate = getUserPerfLocaleTimeZone(context,strDate,strtimeZonePref);
	  		  hmMap.put(ORIGINATED, strDate);  
		  	 } 
			
			mlData.add(hmMap);
			jsonArr = getJsonArrayFromMapList(context, mlData); 
			output.add(DATA, jsonArr);
		} else {
			output.add(KEY_ERROR,"Only 3DXML file can be submitted for auto import.");
		}
	} else {
		output.add(KEY_ERROR,"You don't have privilege to submit for auto import 3dxml. Only owner or the member of 'SDDP JBDTA USER GROUP' user group can modify it.");
	}
	
	return output.build().toString();
}


public String checkUserHasAccess(Context context, String strReqId,String strOwner) throws Exception {
	String strHasAccess = null;
	Map mapApprover = null;
	String strGroupName = null;
	String strGroupId = null;
	StringList objectSelects = new StringList();
	objectSelects.add(DomainConstants.SELECT_ID);
	objectSelects.add(SELECT_ATTRIBUTE_TITLE);
	String strWhere = "attribute[Title] == 'SDDP JBDTA USER GROUP"+"'";
	DomainObject domGroupObj = null;
	String strContextUser = context.getUser();
	try {
		ContextUtil.pushContext(context);
		MapList mlUserGroup = DomainObject.findObjects(context,//Logged in User context
				"Group",//Type pattern
				DomainConstants.QUERY_WILDCARD,//namePattern
				DomainConstants.QUERY_WILDCARD,//revPattern
				DomainConstants.QUERY_WILDCARD,//ownerPattern
				VAULT_ESERVICE_PRODUCTION,//vaultPattern
				strWhere,//whereExpression
				false,//expandType
				objectSelects);//objectSelects
	
		if(mlUserGroup!=null && !mlUserGroup.isEmpty()){
			for(int j =0;j<mlUserGroup.size();j++)
			{				
				mapApprover = (Map)mlUserGroup.get(j);
				strGroupName = (String)mapApprover.get(SELECT_ATTRIBUTE_TITLE);
				strGroupId = (String)mapApprover.get(ID);
				domGroupObj = DomainObject.newInstance(context, strGroupId);
				MapList mlContentItem = domGroupObj.getRelatedObjects(context, // context
						REL_GROUP_MEMBER, // relPatern
						DomainConstants.QUERY_WILDCARD, // typePattern
						objectSelects, // busSelects
						null, // relSelectss
						false, //
						true, //
						(short) 1, //
						"name=="+strOwner+" || name=="+strContextUser,
						EMPTY, 
						0);
				
				
				if(mlContentItem!=null && !mlContentItem.isEmpty() && mlContentItem.size()==1) {
					domGroupObj = DomainObject.newInstance(context, strReqId);
					mlContentItem = domGroupObj.getRelatedObjects(context, // context
							REL_CHANGE_CO_OWNER, // relPatern
							DomainConstants.QUERY_WILDCARD, // typePattern
							objectSelects, // busSelects
							null, // relSelectss
							false, //
							true, //
							(short) 1, //
							"name=="+strContextUser,
							EMPTY, 
							0);
					
					
					if(mlContentItem!=null && mlContentItem.isEmpty())
						DomainRelationship.connect(context, DomainObject.newInstance(context, strReqId), REL_CHANGE_CO_OWNER, DomainObject.newInstance(context, PersonUtil.getPersonObjectID(context, strContextUser)));
					
					strHasAccess = STR_TRUE;
				} else if(strOwner!=null && strOwner.equals(strContextUser)) {
					strHasAccess = STR_TRUE;
				} else {
					strHasAccess = "false";
				}
				
			}
		} else if(strOwner!=null && strOwner.equals(strContextUser)) {
			strHasAccess = STR_TRUE;
		}
		ContextUtil.popContext(context);
	} catch(Exception e){
		strHasAccess = "false";
		e.printStackTrace();
	} finally {
		String sContextUser = context.getUser();
		if(UIUtil.isNotNullAndNotEmpty(sContextUser) && sContextUser.equals(USER_AGENT))
			ContextUtil.popContext(context);
	}
	
	return strHasAccess;
}

public String rejectDDP(Context context, String strId, String strtimeZonePref) throws Exception {
	JsonObjectBuilder output = Json.createObjectBuilder();
	JsonArrayBuilder jsonArr = Json.createArrayBuilder();
	StringList slAttr = new StringList();
    slAttr.add(TYPE);
    slAttr.add(KEY_PHYSICALID);
    slAttr.add(NAME);
    slAttr.add(REVISION);
    slAttr.add(CURRENT);
    slAttr.add(OWNER);
    slAttr.add(ORGANIZATION);
    slAttr.add(ORIGINATED);
    slAttr.add(SELECT_ATTRIBUTE_TITLE);
    slAttr.add("attribute[BOE_DDPImportFileName]");
    slAttr.add("attribute[BOE_DDPSourceFileNames]");
    slAttr.add("attribute[BOE_DDPManifestFileNames]");
    slAttr.add("attribute[BOE_DDPImportProject]");
    slAttr.add("attribute[BOE_ConsumingApplication]");
    slAttr.add("attribute[BOE_DDPSenderOrganization]");
    slAttr.add("attribute[BOE_DDPSenderOrganizationNumber]");
    slAttr.add("attribute[BOE_DDPImportStatus]");
    slAttr.add("attribute[BOE_Imported3DXMLPartName]");
    slAttr.add("from[Reference Document].to.id");
    slAttr.add("attribute[BOE_MDZipDocName]");
    slAttr.add("attribute[Resolution Recommendation]");
	
	Map hmMap = null;
	MapList mlData = new MapList();
	String strDate = null;
	String hasAccess = null;
	MQLCommand mqlCmd = null;
	try {
		
		String strUser = (String)context.getUser();
		DomainObject domImportObj = DomainObject.newInstance(context, strId);
		String strOwner = domImportObj.getInfo(context, OWNER);
		hasAccess = checkUserHasAccess(context,strId,strOwner);
		String strObjNmae = (String)domImportObj.getInfo(context, NAME);
		System.out.println("hasAccess:::::::::::::::::::::"+hasAccess);
		String strMQLSTMT = null;
		String strMQLSTMTComment = null;
		ContextUtil.pushContext(context);
		if(UIUtil.isNotNullAndNotEmpty(hasAccess) && hasAccess.equals(STR_TRUE)) {
			String strResolutionRecommendation = (String)domImportObj.getAttributeValue(context, "Resolution Recommendation");
			String strSourceFileName = (String)domImportObj.getAttributeValue(context, "BOE_DDPSourceFileNames");
			String strMDZIPDocName = (String)domImportObj.getAttributeValue(context, BOE_MDZIP_DOC_NAME);
			
			if(UIUtil.isNotNullAndNotEmpty(strResolutionRecommendation)) {
				MqlUtil.mqlCommand(context, TRIGGER_DOLLER_ONE, OFF);
				domImportObj.setState(context, "Closed");
				MqlUtil.mqlCommand(context, TRIGGER_DOLLER_ONE, ON);
				domImportObj.setAttributeValue(context, "BOE_DDPImportStatus", "RejectDDP");
				MqlUtil.mqlCommand(context, TRIGGER_DOLLER_ONE, OFF);
				if(UIUtil.isNotNullAndNotEmpty(strMDZIPDocName) && strMDZIPDocName.contains("DOC-")) {
					MqlUtil.mqlCommand(context, "delete bus $1 $2 $3", "Document",strMDZIPDocName.trim(),"-");
					output.add("msg","Rejected Supplier DDP Source File - "+strSourceFileName+ " and rejected DDP removed.");
				} else {
					output.add("msg","Rejected Supplier DDP Source File - "+strSourceFileName+ " and rejected DDP removed.");
				}
				domImportObj.setAttributeValue(context, BOE_MDZIP_DOC_NAME, "Rejected DDP Removed");
				hmMap = (Map)domImportObj.getInfo(context, slAttr);
				if(UIUtil.isNotNullAndNotEmpty((String)domImportObj.getInfo(context,"from[Reference Document].to.id"))) 
					MqlUtil.mqlCommand(context, "delete bus $1", (String)domImportObj.getInfo(context,"from[Reference Document].to.id"));
				
				MqlUtil.mqlCommand(context, TRIGGER_DOLLER_ONE, ON);
				notifyUserForSupplierDDPRejected(hmMap,strObjNmae,context, null,strUser);
				strDate = (String)hmMap.get(ORIGINATED);
			  	if(UIUtil.isNotNullAndNotEmpty(strDate)) {
		  		  strDate = getUserPerfLocaleTimeZone(context,strDate,strtimeZonePref);
		  		  hmMap.put(ORIGINATED, strDate);  
			  	 } 
				mlData.add(hmMap);
				jsonArr = getJsonArrayFromMapList(context, mlData); 
				output.add(DATA, jsonArr);
				ContextUtil.popContext(context);
				mqlCmd = new MQLCommand();
				strMQLSTMTComment = "Rejecting DDP Import Request - " + strObjNmae + " due to " + strResolutionRecommendation;
				strMQLSTMT = "mod bus "+strId+" add history RejectDDP comment '" + strMQLSTMTComment +"';";
				mqlCmd.exec(context, strMQLSTMT);
			} else {
				output.add(KEY_ERROR,"Resolution Recommendation attribute value should not be empty before DDP Rejections. Please update the "+strObjNmae+ " properties page.");
			}
		} else {
			output.add(KEY_ERROR,"You don't have privilege to update the DDP Status on object - "+strObjNmae+". Only owner or the member of 'SDDP JBDTA USER GROUP' user group can modify it.");
		}
		
	}catch(Exception e) {
		e.printStackTrace();
	}
	

	return output.build().toString();
}

public String submitForImport(Context context, String strId, String strtimeZonePref) throws Exception {
	JsonObjectBuilder output = Json.createObjectBuilder();
	JsonArrayBuilder jsonArr = Json.createArrayBuilder();
	MQLCommand mqlCmd = null;
	String strMQLSTMT = null;
	String strMQLSTMTComment = null;
	Map hmMap = null;
	MapList mlData = new MapList();
	String strDate = null;
	StringList slAttr = new StringList();
    slAttr.add(TYPE);
    slAttr.add(KEY_PHYSICALID);
    slAttr.add(NAME);
    slAttr.add(REVISION);
    slAttr.add(CURRENT);
    slAttr.add(OWNER);
    slAttr.add(ORGANIZATION);
    slAttr.add(ORIGINATED);
    slAttr.add(SELECT_ATTRIBUTE_TITLE);
    slAttr.add("attribute[BOE_DDPImportFileName]");
    slAttr.add("attribute[BOE_DDPSourceFileNames]");
    slAttr.add("attribute[BOE_DDPManifestFileNames]");
    slAttr.add("attribute[BOE_DDPImportProject]");
    slAttr.add("attribute[BOE_ConsumingApplication]");
    slAttr.add("attribute[BOE_DDPSenderOrganization]");
    slAttr.add("attribute[BOE_DDPSenderOrganizationNumber]");
    slAttr.add("attribute[BOE_DDPImportStatus]");
    slAttr.add("attribute[BOE_Imported3DXMLPartName]");
    slAttr.add("from[Reference Document].to.id");
    slAttr.add("attribute[BOE_MDZipDocName]");
    slAttr.add("attribute[Resolution Recommendation]");
	System.out.println("strId::::submitForImport:::::::"+strId);
	DomainObject domImportObj = DomainObject.newInstance(context, strId);
	String strOwner = domImportObj.getInfo(context, OWNER);
	String hasAccess = checkUserHasAccess(context,strId,strOwner);
	if(UIUtil.isNotNullAndNotEmpty(hasAccess) && hasAccess.equals(STR_TRUE)) {
		String strSourceFileName = (String)domImportObj.getAttributeValue(context, "BOE_DDPSourceFileNames");  
		System.out.println("strSourceFileName::::submitForImport:::::::"+strSourceFileName);
		//if(UIUtil.isNotNullAndNotEmpty(strSourceFileName) && (strSourceFileName.contains(MDZIP_EXTENSION) || strSourceFileName.contains(".xlsx") || strSourceFileName.contains(".xls") || strSourceFileName.contains(".csv") || strSourceFileName.contains(".doc") || (strSourceFileName.contains(EXT_SMALL_ZIP) && !strSourceFileName.contains("prd-")))) {
		if(UIUtil.isNotNullAndNotEmpty(strSourceFileName) && (strSourceFileName.contains(MDZIP_EXTENSION) || strSourceFileName.contains(".xlsx") || strSourceFileName.contains(".xls") || strSourceFileName.contains(".csv") || strSourceFileName.contains(".doc") || strSourceFileName.contains(EXT_SMALL_ZIP))) {
			domImportObj.setAttributeValue(context, "BOE_DDPImportStatus", "ImportedSuccessfully");
			output.add(KEY_SUCCESS,"Successfully Imported .MDZIP/.XLSX/.XLS/.DOC/.CSV/.ZIP type source file - "+strSourceFileName);
			hmMap = (Map)domImportObj.getInfo(context, slAttr);
			strDate = (String)hmMap.get(ORIGINATED);
		  	if(UIUtil.isNotNullAndNotEmpty(strDate)) {
	  		  strDate = getUserPerfLocaleTimeZone(context,strDate,strtimeZonePref);
	  		  hmMap.put(ORIGINATED, strDate);  
		  	 } 
			mlData.add(hmMap);
			jsonArr = getJsonArrayFromMapList(context, mlData); 
			output.add(DATA, jsonArr);
			ContextUtil.pushContext(context);
			MqlUtil.mqlCommand(context, TRIGGER_DOLLER_ONE, OFF);
			domImportObj.setState(context, "Closed");
			MqlUtil.mqlCommand(context, TRIGGER_DOLLER_ONE, ON);
			ContextUtil.popContext(context);
			mqlCmd = new MQLCommand();
			strMQLSTMTComment = "Manual Import has been approved by the user - " + PersonUtil.getFullName(context, context.getUser());
			strMQLSTMT = "mod bus "+strId+" add history ManualImport comment '" + strMQLSTMTComment +"';";
			mqlCmd.exec(context, strMQLSTMT);
		} else {
			output.add(KEY_ERROR,"Only .MDZIP/.XLSX/.XLS/.DOC/.CSV/.ZIP  files are expected for Processing. Zip file with no 3DXML or other expected format will not processed.");
		}
		
		output.add("msg","Successfully Imported MDZIP.");
	} else {
		output.add(KEY_ERROR,"You don't have privilege to submit for import .MDZIP/.XLSX/.XLS/.DOC/.CSV/.ZIP. Only owner or the member of 'SDDP JBDTA USER GROUP' user group can modify it.");
	}
	
	return output.build().toString();
}

public String dxmlImportedManually(Context context, String strId, String strtimeZonePref) throws Exception {
	JsonObjectBuilder output = Json.createObjectBuilder();
	StringList slAttr = new StringList();
    slAttr.add(TYPE);
    slAttr.add(KEY_PHYSICALID);
    slAttr.add(NAME);
    slAttr.add(REVISION);
    slAttr.add(CURRENT);
    slAttr.add(OWNER);
    slAttr.add(ORGANIZATION);
    slAttr.add(ORIGINATED);
    slAttr.add(SELECT_ATTRIBUTE_TITLE);
    slAttr.add("attribute[BOE_DDPImportFileName]");
    slAttr.add("attribute[BOE_DDPSourceFileNames]");
    slAttr.add("attribute[BOE_DDPManifestFileNames]");
    slAttr.add("attribute[BOE_DDPImportProject]");
    slAttr.add("attribute[BOE_ConsumingApplication]");
    slAttr.add("attribute[BOE_DDPSenderOrganization]");
    slAttr.add("attribute[BOE_DDPSenderOrganizationNumber]");
    slAttr.add("attribute[BOE_DDPImportStatus]");
    slAttr.add("attribute[BOE_Imported3DXMLPartName]");
    slAttr.add("from[Reference Document].to.id");
    slAttr.add("attribute[BOE_MDZipDocName]");
    slAttr.add("attribute[Resolution Recommendation]");
	JsonArrayBuilder jsonArr = Json.createArrayBuilder();
	Map hmMap = null;
	MapList mlData = new MapList();
	String strDate = null;
	MQLCommand mqlCmd = null;
	String strMQLSTMT = null;
	String strMQLSTMTComment = null;
	DomainObject domImportObj = DomainObject.newInstance(context, strId);
	String strOwner = domImportObj.getInfo(context, OWNER);
	String hasAccess = checkUserHasAccess(context,strId,strOwner);
	
	if(UIUtil.isNotNullAndNotEmpty(hasAccess) && hasAccess.equals(STR_TRUE)) {
		
		String strSourceFileName = (String)domImportObj.getAttributeValue(context, "BOE_DDPSourceFileNames");  
		String strImported3DXMLPartName = (String)domImportObj.getAttributeValue(context, "BOE_Imported3DXMLPartName");  
		
		
		if(UIUtil.isNotNullAndNotEmpty(strImported3DXMLPartName)) {
			if(UIUtil.isNotNullAndNotEmpty(strSourceFileName) && strSourceFileName.contains(EXT_SMALL_3DXML)) {
				domImportObj.setAttributeValue(context, "BOE_DDPImportStatus", "ImportedSuccessfully");
				output.add(KEY_SUCCESS,"Successfully Imported 3DXML source file manually.");
				hmMap = (Map)domImportObj.getInfo(context, slAttr);
				strDate = (String)hmMap.get(ORIGINATED);
			  	if(UIUtil.isNotNullAndNotEmpty(strDate)) {
		  		  strDate = getUserPerfLocaleTimeZone(context,strDate,strtimeZonePref);
		  		  hmMap.put(ORIGINATED, strDate);  
			  	 } 
				mlData.add(hmMap);
				jsonArr = getJsonArrayFromMapList(context, mlData); 
				output.add(DATA, jsonArr);
				ContextUtil.pushContext(context);
				MqlUtil.mqlCommand(context, TRIGGER_DOLLER_ONE, OFF);
				domImportObj.setState(context, "Closed");
				MqlUtil.mqlCommand(context, TRIGGER_DOLLER_ONE, ON);
				ContextUtil.popContext(context);
				mqlCmd = new MQLCommand();
				strMQLSTMTComment = "Manual Import has been approved by the user - " + PersonUtil.getFullName(context, context.getUser());
				strMQLSTMT = "mod bus "+strId+" add history ManualImport comment '" + strMQLSTMTComment +"';";
				mqlCmd.exec(context, strMQLSTMT);
				
			} else {
				output.add(KEY_ERROR,"Only .3DXML type file can be submitted as imported manually.");
			}	
		} else {
			output.add(KEY_ERROR,"Imported 3DXML Part's Name attribute value can't be empty. Please update the Part Name where .3dxml is imported manually.");
		}
		
		output.add("msg","Successfully Imported 3DXML manually.");
	} else {
		output.add(KEY_ERROR,"You don't have privilege to update DDP status imported 3dxml manually. Only owner or the member of 'SDDP JBDTA USER GROUP' user group can modify it.");
	}
	return output.build().toString();
}


public String allowToPublishContent(Context context, String strId) throws Exception {
	JsonObjectBuilder output = Json.createObjectBuilder();
	ContextUtil.pushContext(context);
	DomainObject domPackageObj = DomainObject.newInstance(context, strId);
	
	StringList objectSelects = new StringList();
	objectSelects.add(REVISION);
	objectSelects.add(CURRENT);
	objectSelects.add(TYPE);
	objectSelects.add(NAME);
	objectSelects.add(OWNER);
	objectSelects.add(KEY_PHYSICALID);
	objectSelects.add("attribute[PLMEntity.V_Name]");
	
	StringList relSelects = new StringList();
    relSelects.add(DomainConstants.SELECT_RELATIONSHIP_ID);
    relSelects.add(SELECT_TDP_PACKAGE_CONTENT_ALLOW_TO_PUBLISH);
    
    MapList mlPKGContentItem = domPackageObj.getRelatedObjects(context, // context
			REL_PACKAGE_CONTENT, // relPatern
			DomainConstants.QUERY_WILDCARD, // typePattern
			objectSelects, // busSelects
			relSelects, // relSelectss
			false, //
			true, //
			(short) 1, //
			EMPTY,
			EMPTY, 
			0);
    
	boolean isAllowToPublishUpdated = false;
	Map hmMap = null;
	int mlLen = 0;
	String partRelId = null;
	String partAllowToPublish = null;
	DomainRelationship domRel = null;
	if (mlPKGContentItem!=null && !mlPKGContentItem.isEmpty()) {
		mlLen = mlPKGContentItem.size();
		for(int i=0;i<mlLen;i++) {
			hmMap = (Map)mlPKGContentItem.get(i);
			partAllowToPublish = (String)hmMap.get(SELECT_TDP_PACKAGE_CONTENT_ALLOW_TO_PUBLISH);
			if(UIUtil.isNullOrEmpty(partAllowToPublish)) {
				isAllowToPublishUpdated = true;
				partRelId = (String)hmMap.get(DomainConstants.SELECT_RELATIONSHIP_ID);
				domRel = DomainRelationship.newInstance(context, partRelId);
				domRel.open(context);
				domRel.setAttributeValue(context, "TDP_PackageContent.AllowToPublish", "Not Applicable");
				domRel.close(context);
				output.add(KEY_SUCCESS,true);
				output.add("msg","AllowToPublish is updated for the package contents.");
			}
		}
		
		if(!isAllowToPublishUpdated) {
			output.add("info",true);
			output.add("msg","AllowToPublish is already updated for the package contents.");
		}
    	
    } else {
    	output.add("info",true);
		output.add("msg","Please add the package contents before clicking AllowToPublish.");
    }
	ContextUtil.popContext(context);
	return output.build().toString();
}

public String setPackageOrPublicationORG(Context context, String strId, String strReceivingOrganizationName, String strFilterByParts, String strConsumingApplication) throws Exception {
	JsonObjectBuilder output = Json.createObjectBuilder();
	String strResult = null;
	
	
	if(UIUtil.isNotNullAndNotEmpty(strReceivingOrganizationName) && UIUtil.isNotNullAndNotEmpty(strFilterByParts)) {
		
		addInterface(context, strId, "BOE_TDPPackageExt");
		
		strResult = MqlUtil.mqlCommand(context, "mod bus $1 $2 $3 $4 $5 $6 $7", strId, "BOE_TDPReceivingOrganizationName",strReceivingOrganizationName,"BOE_TDPFilterByParts",strFilterByParts,"BOE_TDPConsumingApplication",strConsumingApplication);
		
		if(strResult.contains(SUCCESSFULLY_MODIFIED) || strResult.equals("")) {
			output.add(KEY_SUCCESS,true);
			output.add("msg","Successfully modified organization");
		} else {
			output.add(KEY_ERROR, true);
			output.add("msg",strResult);
		}
	}
	return output.build().toString();
}

public String getPackageAttributes(Context context, String strId) throws Exception {
	JsonObjectBuilder output = Json.createObjectBuilder();
	JsonObjectBuilder jsonArrt = Json.createObjectBuilder();
	ContextUtil.pushContext(context);
	DomainObject domPartObj = DomainObject.newInstance(context, strId);
	
	Map hmMapAttr = (Map)domPartObj.getAttributeMap(context);
	
	if (hmMapAttr!=null && !hmMapAttr.isEmpty()) {
		
		jsonArrt = getJsonArrayFromMap(context, hmMapAttr); 
    	output.add(DATA,jsonArrt.build());
    	output.add(KEY_SUCCESS,true);
    	ContextUtil.popContext(context);
    } else {
    	output.add(DATA,jsonArrt.build());
    	output.add(KEY_ERROR,true);
    }
	
	return output.build().toString();
}

public String getInstanceRefHasChildPart(Context context, String strId) throws Exception {
	
	JsonObjectBuilder output = Json.createObjectBuilder();
	JsonArrayBuilder jsonArr = Json.createArrayBuilder();
	ContextUtil.pushContext(context);
	DomainObject domPartObj = DomainObject.newInstance(context, strId);
	
	StringList objectSelects = new StringList();
	objectSelects.add(TYPE);
    objectSelects.add(KEY_PHYSICALID);
    objectSelects.add(NAME);
    objectSelects.add(REVISION);
    objectSelects.add(CURRENT);
    objectSelects.add(OWNER);
    objectSelects.add(ORGANIZATION);
    objectSelects.add(ORIGINATED);
    objectSelects.add("attribute[RepoPrivilege]");
    objectSelects.add(SELECT_ATTRIBUTE_TITLE);
    objectSelects.add("attribute[PLMEntity.V_Name]");
    objectSelects.add("to[TDP_PackageContent]");
    objectSelects.add("to[VPMInstance].from.physicalid");
	objectSelects.add("to[VPMInstance].from.name");
	objectSelects.add("to[VPMInstance].from.attribute[RepoPrivilege]");
	objectSelects.add("from[Reference Document].to.format.file.name");
	
    
    StringList relSelects = new StringList();
    relSelects.add(DomainConstants.SELECT_RELATIONSHIP_ID);
    
    MapList mlChildItem = domPartObj.getRelatedObjects(context, // context
			"VPMInstance", // relPatern
			DomainConstants.QUERY_WILDCARD, // typePattern
			objectSelects, // busSelects
			relSelects, // relSelectss
			false, //
			true, //
			(short) 0, //
			EMPTY,
			EMPTY, 
			0);
	
	if (mlChildItem!=null && !mlChildItem.isEmpty()) {
		
    	jsonArr = getJsonArrayFromMapList(context, mlChildItem); 
    	output.add(DATA,jsonArr.build());
    	output.add(KEY_SUCCESS,true);
    	ContextUtil.popContext(context);
    } else {
    	output.add(DATA,jsonArr.build());
    	output.add(KEY_ERROR,true);
    }
	
	return output.build().toString();
}

public String getObjectdetails(Context context, String strId) throws Exception {
	JsonObjectBuilder output = Json.createObjectBuilder();
	JsonArrayBuilder jsonArr = Json.createArrayBuilder();
	ContextUtil.pushContext(context);
	DomainObject domPackageObj = DomainObject.newInstance(context, strId);
	StringList objectSelects = new StringList();
	objectSelects.add(REVISION);
	objectSelects.add(CURRENT);
	objectSelects.add(TYPE);
	objectSelects.add(NAME);
	objectSelects.add(OWNER);
	objectSelects.add(KEY_PHYSICALID);
	objectSelects.add(SELECT_BOE_TDP_EXCHANGED_STATUS);
	Map hmMap = domPackageObj.getInfo(context, objectSelects);
	if(hmMap!=null && !hmMap.isEmpty()) {
		MapList ml = new MapList();
		ml.add(hmMap);
		jsonArr = getJsonArrayFromMapList(context, ml); 
		
	}
	ContextUtil.popContext(context);
	output.add(DATA,jsonArr.build());
	return output.build().toString();
}

public String getPackageContents(Context context, String strId) throws Exception {
	
	JsonObjectBuilder output = Json.createObjectBuilder();
	JsonArrayBuilder jsonArr = Json.createArrayBuilder();
	ContextUtil.pushContext(context);
	DomainObject domPackageObj = DomainObject.newInstance(context, strId);
	String isLastRev = STR_TRUE;
	
	String strRecivingORG = (String)domPackageObj.getAttributeValue(context, "BOE_TDPReceivingOrganizationName");
	String strORG = (String)domPackageObj.getAttributeValue(context, "BOE_TDPFilterByParts");
	String strModelTypes = (String)domPackageObj.getAttributeValue(context, "BOE_TDPModelManifestType");
	
	StringList objectSelects = new StringList();
	objectSelects.add(REVISION);
	objectSelects.add(CURRENT);
	objectSelects.add(TYPE);
	objectSelects.add(NAME);
	objectSelects.add(OWNER);
	objectSelects.add(KEY_PHYSICALID);
	objectSelects.add("attribute[PLMEntity.V_Name]");
	objectSelects.add(SELECT_ATTRIBUTE_TITLE);
	objectSelects.add(DomainConstants.SELECT_DESCRIPTION);
	objectSelects.add(TO_PROTECTED_ITEM_FROM_EXPORT_CONTROL_CLASS_NAME);
    objectSelects.add(TO_PROTECTED_ITEM_FROM_IP_CONTROL_CLASS_NAME);
    
    StringList relSelects = new StringList();
    relSelects.add(DomainConstants.SELECT_RELATIONSHIP_ID);
    relSelects.add(SELECT_TDP_PACKAGE_CONTENT_ALLOW_TO_PUBLISH);
    
    MapList mlPKGContentItem = domPackageObj.getRelatedObjects(context, // context
			REL_PACKAGE_CONTENT, // relPatern
			DomainConstants.QUERY_WILDCARD, // typePattern
			objectSelects, // busSelects
			relSelects, // relSelectss
			false, //
			true, //
			(short) 1, //
			EMPTY,
			EMPTY, 
			0);
	
	
	Map hmMap = null;
	int mlLen = 0;
	String partId = null;
	String allowToPublish = null;
	String derivedOutPutId = null;
	StringList slRevIds = null;
	DomainObject domPartObj = null;
	MapList mlPKGContentItemFinal = new MapList();
	if (mlPKGContentItem!=null && !mlPKGContentItem.isEmpty()) {
		mlLen = mlPKGContentItem.size();
		for(int i=0;i<mlLen;i++) {
			hmMap = (Map)mlPKGContentItem.get(i);
			partId = (String)hmMap.get(KEY_PHYSICALID);
			allowToPublish = (String)hmMap.get(SELECT_TDP_PACKAGE_CONTENT_ALLOW_TO_PUBLISH);
			domPartObj = DomainObject.newInstance(context, partId);
			slRevIds = (StringList)domPartObj.getInfoList(context, "revisions.physicalid");
			derivedOutPutId = (String)domPartObj.getInfo(context, FROM_BOE_DERIVED_OUTPUT_RELATIONSHIP_TO_PHYSICAL_ID);
			if(slRevIds!=null && slRevIds.size()>1)
				isLastRev = "false";
			else
				isLastRev = STR_TRUE;
			
			hmMap.put("isLastRevision", isLastRev);
			hmMap.put("modelTypes", strModelTypes);
			if(UIUtil.isNotNullAndNotEmpty(allowToPublish))
				hmMap.put("AllowToPublish", allowToPublish);
			else
				hmMap.put("AllowToPublish", "");
			
			if(UIUtil.isNotNullAndNotEmpty(derivedOutPutId))
				hmMap.put("filesInfo", derivedOutPutId);
			else {
				if(domPartObj.isKindOf(context, "Document"))
					hmMap.put("filesInfo", partId);
				else if(domPartObj.isKindOf(context, "Requirement Specification")){
					
					MapList mlItem = domPartObj.getRelatedObjects(context, // context
							"Reference Document", // relPatern
							DomainConstants.QUERY_WILDCARD, // typePattern
							objectSelects, // busSelects
							relSelects, // relSelects
							false, //
							true, //
							(short) 0, //
							EMPTY,
							EMPTY, 
							0);
					
					if(mlItem.size()>0) {
						Map map2 = null;
					    for (int ii = 0; ii < mlItem.size(); ii++) {
					    	map2 = (Map)mlItem.get(ii);
					    	hmMap.put("filesInfo", (String)map2.get(KEY_PHYSICALID));
					    } 
					} else {
						hmMap.put("filesInfo", "");
					}
				}
			}
			
			mlPKGContentItemFinal.add(hmMap);
		}
		
		
    	jsonArr = getJsonArrayFromMapList(context, mlPKGContentItemFinal); 
    	ContextUtil.popContext(context);
    }
	
    output.add(DATA,jsonArr.build());
	output.add(KEY_SUCCESS,true);
	output.add("recivingORG",strRecivingORG);
	output.add("filterByParts",strORG);
	return output.build().toString();
}

public String getPartDerivedOutputFiles(Context context, String strId, String timeZonePref) throws Exception {
	
	JsonObjectBuilder output = Json.createObjectBuilder();
	JsonObjectBuilder outputTemp = null;
	JsonArrayBuilder jsonArrTemp = Json.createArrayBuilder();
	JsonArrayBuilder jsonArr = Json.createArrayBuilder();
	DomainObject domDerivedObj = DomainObject.newInstance(context, strId);
	StringList objectSelects = new StringList();
	objectSelects.add("format.file.name");
	objectSelects.add("format.file.format");
	objectSelects.add("format.file.modified");
	objectSelects.add(OWNER);
	objectSelects.add(KEY_PHYSICALID);
	objectSelects.add(SELECT_DERIVEDOUTPUT_ENTITY_DERIVEDOUTPUT_STREAM_MANIFEST);
	
	Map hmMapInfo = domDerivedObj.getInfo(context, objectSelects);
	StringList slFileName = null;
	StringList slFileFormat = null;
	StringList slFileModified = null;
	String strUploadOptions = null;
	int slSize = 0;
	if(hmMapInfo!=null && !hmMapInfo.isEmpty()) {
		strUploadOptions = (String)hmMapInfo.get(SELECT_DERIVEDOUTPUT_ENTITY_DERIVEDOUTPUT_STREAM_MANIFEST);
		if(hmMapInfo.get("format.file.name") instanceof StringList) {
			slFileName = (StringList)hmMapInfo.get("format.file.name");
			slFileFormat = (StringList)hmMapInfo.get("format.file.format");
			slFileModified = (StringList)hmMapInfo.get("format.file.modified");
			
			
			slSize = slFileName.size();
			for(int i=0;i<slSize;i++) {
				outputTemp = Json.createObjectBuilder();
				outputTemp.add(FILE_NAME, (String)slFileName.getElement(i));
				if(UIUtil.isNotNullAndNotEmpty(strUploadOptions) && strUploadOptions.contains(ELYSIUM_FILE+(String)slFileName.getElement(i))) {
					outputTemp.add("fileFormat", (String)slFileFormat.getElement(i) +" From Elysium");
				} else {
					outputTemp.add("fileFormat", (String)slFileFormat.getElement(i));
				}
				
				outputTemp.add("filemodifieddate", (String)getUserPerfLocaleTimeZone(context,(String)slFileModified.getElement(i),timeZonePref));
				outputTemp.add("fileSource", "DerivedOutput");
				outputTemp.add("downloadable", STR_TRUE);
				outputTemp.add(OWNER, (String)PersonUtil.getFullName(context, (String)hmMapInfo.get(OWNER)));
				outputTemp.add(ID, (String)hmMapInfo.get(KEY_PHYSICALID));
				jsonArrTemp.add(outputTemp);
			}
		} else {
			outputTemp = Json.createObjectBuilder();
			outputTemp.add(FILE_NAME, (String)hmMapInfo.get("format.file.name"));
			if(UIUtil.isNotNullAndNotEmpty(strUploadOptions) && strUploadOptions.contains(ELYSIUM_FILE+(String)hmMapInfo.get("format.file.format"))) {
				outputTemp.add("fileFormat", (String)hmMapInfo.get("format.file.format") +" From Elysium");
			} else {
				outputTemp.add("fileFormat", (String)hmMapInfo.get("format.file.format"));
			}
			outputTemp.add("filemodifieddate", (String)getUserPerfLocaleTimeZone(context,(String)hmMapInfo.get("format.file.modified"),timeZonePref));
			
			outputTemp.add("fileSource", "DerivedOutput");
			outputTemp.add("downloadable", STR_TRUE);
			outputTemp.add(OWNER, (String)PersonUtil.getFullName(context, (String)hmMapInfo.get(OWNER)));
			outputTemp.add(ID, (String)hmMapInfo.get(KEY_PHYSICALID));
			jsonArrTemp.add(outputTemp);
		}
		
	}
	
	jsonArr.add(jsonArrTemp);
	
	output.add(DATA,jsonArr.build());
	output.add(KEY_SUCCESS,true);
	return output.build().toString();
}


public String getExpandedExchangedPartsStatusWithIds(Context context,String strId) throws Exception {
    JsonObjectBuilder output = Json.createObjectBuilder();
    JsonArrayBuilder jsonArr = Json.createArrayBuilder();
    String sReturn = EMPTY;
    StringList objectSelects = new StringList();
    objectSelects.add(TYPE);
    objectSelects.add(KEY_PHYSICALID);
    objectSelects.add(NAME);
    objectSelects.add(REVISION);
    objectSelects.add(CURRENT);
    objectSelects.add(OWNER);
    objectSelects.add(ORGANIZATION);
    objectSelects.add(ORIGINATED);
    objectSelects.add("attribute[RepoPrivilege]");
    objectSelects.add("attribute[PLMEntity.V_Name]");
    objectSelects.add("to[TDP_PackageContent]");
    objectSelects.add("to[VPMInstance].from.physicalid");
	objectSelects.add("to[VPMInstance].from.name");
	objectSelects.add("to[VPMInstance].from.attribute[RepoPrivilege]");
	
	
	StringList relSelects = new StringList();
    relSelects.add(DomainConstants.SELECT_RELATIONSHIP_ID);
    relSelects.add(DomainConstants.SELECT_LEVEL);
    
    DomainObject domObj = null;
    StringList slIds = FrameworkUtil.split(strId, PIPE);
    int slLen = slIds.size();
    String strWhere = EMPTY;
    for(int i=0;i<slLen;i++) {
    	strWhere+= "physicalid=="+slIds.get(i);
    	if(i<slLen-1)
    		strWhere+= " && ";
    	
    	domObj = DomainObject.newInstance(context, slIds.get(i));
    }
    ContextUtil.pushContext(context);
    
    MapList mlChildItem = domObj.getRelatedObjects(context, // context
			"VPMInstance", // relPatern
			DomainConstants.QUERY_WILDCARD, // typePattern
			objectSelects, // busSelects
			relSelects, // relSelectss
			false, //
			true, //
			(short) 1, //
			EMPTY,
			EMPTY, 
			0);
	
    
    if (!mlChildItem.isEmpty()) {
    	mlChildItem.addSortKey(ORIGINATED, "ascending", "date");
    	mlChildItem.sort();
    	jsonArr = getJsonArrayFromMapList(context, mlChildItem); 
    	ContextUtil.popContext(context);
    }
    output.add(DATA, jsonArr);
    return output.build().toString();
  }


public String getExchangedPartsStatusWithIds(Context context,String strId) throws Exception {
    JsonObjectBuilder output = Json.createObjectBuilder();
    JsonArrayBuilder jsonArr = Json.createArrayBuilder();
    String sReturn = EMPTY;
    StringList objectSelects = new StringList();
    objectSelects.add(TYPE);
    objectSelects.add(KEY_PHYSICALID);
    objectSelects.add(NAME);
    objectSelects.add(REVISION);
    objectSelects.add(CURRENT);
    objectSelects.add(OWNER);
    objectSelects.add(ORGANIZATION);
    objectSelects.add(ORIGINATED);
    objectSelects.add("attribute[RepoPrivilege]");
    objectSelects.add(SELECT_ATTRIBUTE_TITLE);
    objectSelects.add("attribute[PLMEntity.V_Name]");
    objectSelects.add("to[TDP_PackageContent]");
    objectSelects.add("to[VPMInstance].from.physicalid");
	objectSelects.add("to[VPMInstance].from.name");
	objectSelects.add("to[VPMInstance].from.attribute[RepoPrivilege]");
	objectSelects.add("from[Reference Document].to.format.file.name");
	
	StringList relSelects = new StringList();
    relSelects.add(DomainConstants.SELECT_RELATIONSHIP_ID);
    relSelects.add(DomainConstants.SELECT_LEVEL);
    String strPartId = null; 
    DomainObject domObj = null;
    StringList slIds = FrameworkUtil.split(strId, PIPE);
    int slLen = slIds.size();
    String strWhere = EMPTY;
    for(int i=0;i<slLen;i++) {
    	strWhere+= "physicalid=="+slIds.get(i);
    	if(i<slLen-1)
    		strWhere+= " && ";
    	
    	domObj = DomainObject.newInstance(context, slIds.get(i));
    	strPartId = (String)slIds.get(i);
    }
    ContextUtil.pushContext(context);
    MapList mlChildItem = null;
    MapList mlData = null;
    boolean isReqSecOrReq = false;
    if(domObj.isKindOf(context, "General Library")) {
    	mlData = DomainObject.findObjects(context, 
                "General Library", 
                QUERY_WILDCARD, 
                QUERY_WILDCARD, 
                QUERY_WILDCARD, 
                QUERY_WILDCARD, 
                strWhere,
                false, 
                objectSelects);
    } else if(domObj.isKindOf(context, "Requirement Specification") || domObj.isKindOf(context, "Requirement")) {
    	mlData = DomainObject.findObjects(context, 
                "Requirement*", 
                QUERY_WILDCARD, 
                QUERY_WILDCARD, 
                QUERY_WILDCARD, 
                QUERY_WILDCARD, 
                strWhere,
                false, 
                objectSelects);
    	
    	 mlChildItem = domObj.getRelatedObjects(context, // context
    				"Specification Structure", // relPatern
    				DomainConstants.QUERY_WILDCARD, // typePattern
    				objectSelects, // busSelects
    				relSelects, // relSelectss
    				false, //
    				true, //
    				(short) 0, //
    				EMPTY,
    				EMPTY, 
    				0);
    } else {

    	mlData = DomainObject.findObjects(context, 
                "VPMReference", 
                QUERY_WILDCARD, 
                QUERY_WILDCARD, 
                QUERY_WILDCARD, 
                "vplm", 
                strWhere,
                false, 
                objectSelects);
    	
    	 mlChildItem = domObj.getRelatedObjects(context, // context
    				"VPMInstance", // relPatern
    				DomainConstants.QUERY_WILDCARD, // typePattern
    				objectSelects, // busSelects
    				relSelects, // relSelectss
    				false, //
    				true, //
    				(short) 0, //
    				EMPTY,
    				EMPTY, 
    				0);
    }
   
    MapList mlFData = new MapList();
    Map hmMap = null;
    Map hmMapTemp = null;
    if (mlData!=null && !mlData.isEmpty()) {
      hmMap  = (Map)mlData.get(0);
      hmMap.put(DomainConstants.SELECT_LEVEL, "0");
      mlFData.add(hmMap);
      
      if(mlChildItem!=null && !mlChildItem.isEmpty()) {
    	  mlFData.addAll(mlChildItem);
    	  
      }
      
      jsonArr = getJsonArrayFromMapList(context, mlFData); 
      ContextUtil.popContext(context);
    }
    output.add(DATA, jsonArr);
    return output.build().toString();
  }

public String getDDPExchangedStatus(Context context,String strtimeZonePref) throws Exception {
    JsonObjectBuilder output = Json.createObjectBuilder();
    JsonArrayBuilder jsonArr = Json.createArrayBuilder();
    String sReturn = EMPTY;
    StringList objectSelects = new StringList();
    objectSelects.add(TYPE);
    objectSelects.add(KEY_PHYSICALID);
    objectSelects.add(NAME);
    objectSelects.add(REVISION);
    objectSelects.add(CURRENT);
    objectSelects.add(OWNER);
    objectSelects.add(ORGANIZATION);
    objectSelects.add(ORIGINATED);
    objectSelects.add(SELECT_BOE_TDP_EXCHANGED_STATUS);
    objectSelects.add(TO_TDP_PACKAGE_PUBLICATION_FROM_ATTRIBUTE_BOE_TDP_RECEIVING_ORGANIZATION_NAME);
    objectSelects.add(TO_TDP_PACKAGE_PUBLICATION_FROM_ATTRIBUTE_TDP_EXPORT_FORMATS);
    ContextUtil.pushContext(context);
    MapList mlData = DomainObject.findObjects(context, 
            "TDP_PackagePublication", 
            QUERY_WILDCARD, 
            QUERY_WILDCARD, 
            QUERY_WILDCARD, 
            VAULT_ESERVICE_PRODUCTION, 
            "attribute[BOE_TDPDDPExchangedStatus]!=''",
            false, 
            objectSelects);
    
    MapList mlFData = new MapList();
    String strTDPDDPExchangedStatus = null;
    StringList slTDPDDPExchangedStatus = null;
    int slTDPDDPExchangedStatusSize = 0;
    String strDate = null;
    int mlDataSize = mlData.size();
    Map hmMap = null;
    if (!mlData.isEmpty()) {
      for(int i=0;i<mlDataSize;i++) {
    	  hmMap = (Map)mlData.get(i);
    	  strTDPDDPExchangedStatus = (String)hmMap.get(SELECT_BOE_TDP_EXCHANGED_STATUS);
    	  if(UIUtil.isNotNullAndNotEmpty(strTDPDDPExchangedStatus)) {
    		  slTDPDDPExchangedStatus = FrameworkUtil.split(strTDPDDPExchangedStatus,PIPE);
    		  slTDPDDPExchangedStatusSize = slTDPDDPExchangedStatus.size();
    		  strDate = (String)slTDPDDPExchangedStatus.elementAt(2);
    		  strDate = getUserPerfLocaleTimeZone(context,strDate,strtimeZonePref);
    		  strTDPDDPExchangedStatus = EMPTY;
    		  for(int ii=0;ii<slTDPDDPExchangedStatusSize;ii++) {
    			  if(ii==2)
    				  strTDPDDPExchangedStatus +=  strDate;
    			  else
    				  strTDPDDPExchangedStatus +=  slTDPDDPExchangedStatus.elementAt(ii);
    			  
    			  
    			  if(ii<slTDPDDPExchangedStatusSize - 1) {
    				  strTDPDDPExchangedStatus += PIPE;
    			  }

    		  }
    		  
    		  hmMap.put(SELECT_BOE_TDP_EXCHANGED_STATUS, strTDPDDPExchangedStatus);
    		  mlFData.add(hmMap);
    	  } else {
    		  mlFData.add(hmMap);
    	  }
      }
      	
      jsonArr = getJsonArrayFromMapList(context, mlFData); 
      ContextUtil.popContext(context);
    }
    output.add(DATA, jsonArr);
    return output.build().toString();
  }

public String getImportedDDPStatus(Context context,String strtimeZonePref) throws Exception {
    JsonObjectBuilder output = Json.createObjectBuilder();
    JsonArrayBuilder jsonArr = Json.createArrayBuilder();
    String sReturn = EMPTY;
    StringList objectSelects = new StringList();
    objectSelects.add(TYPE);
    objectSelects.add(KEY_PHYSICALID);
    objectSelects.add(NAME);
    objectSelects.add(REVISION);
    objectSelects.add(CURRENT);
    objectSelects.add(OWNER);
    objectSelects.add(ORGANIZATION);
    objectSelects.add(ORIGINATED);
    objectSelects.add(SELECT_ATTRIBUTE_TITLE);
    objectSelects.add("attribute[BOE_DDPImportFileName]");
    objectSelects.add("attribute[BOE_DDPSourceFileNames]");
    objectSelects.add("attribute[BOE_DDPManifestFileNames]");
    objectSelects.add("attribute[BOE_DDPImportProject]");
    objectSelects.add("attribute[BOE_ConsumingApplication]");
    objectSelects.add("attribute[BOE_DDPSenderOrganization]");
    objectSelects.add("attribute[BOE_DDPSenderOrganizationNumber]");
    objectSelects.add("attribute[BOE_DDPImportStatus]");
    objectSelects.add("attribute[BOE_Imported3DXMLPartName]");
    objectSelects.add("from[Reference Document].to.id");
    objectSelects.add("attribute[BOE_MDZipDocName]");
    objectSelects.add("attribute[Resolution Recommendation]");
    
    String strWhere = DomainConstants.SELECT_ORIGINATED+" <= '"+getPastDurationDate(DDP_REQUEST_DELETE_DURATION)+"'";
    
    ContextUtil.pushContext(context);
    //autoDeleteSDDPReqData180DaysOlderObject(context, strWhere,objectSelects,output);
    
    MapList mlData = DomainObject.findObjects(context, 
    		TYPE_BOE_DDP_IMPORT_REQUESTED_DATA, 
            QUERY_WILDCARD, 
            QUERY_WILDCARD, 
            QUERY_WILDCARD, 
            VAULT_ESERVICE_PRODUCTION, 
            null,
            false, 
            objectSelects);
    
    MapList mlFData = new MapList();
    String strTDPDDPExchangedStatus = null;
    StringList slTDPDDPExchangedStatus = null;
    int slTDPDDPExchangedStatusSize = 0;
    String strDate = null;
    int mlDataSize = mlData.size();
    Map hmMap = null;
    if (!mlData.isEmpty()) {
    	mlData.addSortKey(ORIGINATED, "descending", "date");
    	mlData.sort();
      for(int i=0;i<mlDataSize;i++) {
    	  
    	  hmMap = (Map)mlData.get(i);
    	  strDate = (String)hmMap.get(ORIGINATED);
    	  if(UIUtil.isNotNullAndNotEmpty(strDate)) {
    		  strDate = getUserPerfLocaleTimeZone(context,strDate,strtimeZonePref);
    		  hmMap.put(ORIGINATED, strDate);
    		  mlFData.add(hmMap);
    	  } else {
    		  mlFData.add(hmMap);
    	  }
      }
      	
      jsonArr = getJsonArrayFromMapList(context, mlFData); 
      
    }
    ContextUtil.popContext(context);
    output.add(DATA, jsonArr);
    return output.build().toString();
  }

private String getPastDurationDate(String duration) {
	LocalDate serverDateTime = LocalDate.now();
	LocalDate pastDate = serverDateTime.minusDays(Long.parseLong(duration));
    DateTimeFormatter formatter = DateTimeFormatter.ofPattern(M_D_YYYY_H_MM_SS_A);
    String formattedPastDate = pastDate.atStartOfDay().format(formatter);
	return formattedPastDate;
}

private void autoDeleteSDDPReqData180DaysOlderObject(Context context, String strWhere, StringList objectSelects, JsonObjectBuilder output) throws Exception {
    MapList mlData = DomainObject.findObjects(context, 
    		TYPE_BOE_DDP_IMPORT_REQUESTED_DATA, 
            QUERY_WILDCARD, 
            QUERY_WILDCARD, 
            QUERY_WILDCARD, 
            VAULT_ESERVICE_PRODUCTION, 
            strWhere,
            false, 
            objectSelects);
    
    int mlDataSize = mlData.size();
    Map hmMap = null;
    String strReqID = null;
    String strReqDDPDOCID = null;
    String strMDZIPDOCName = null;
    String strDDPImportStatus = null;
    counter = 0;
    if (!mlData.isEmpty()) {
      for(int i=0;i<mlDataSize;i++) {
    	  hmMap = (Map)mlData.get(i);
    	  strReqID = (String)hmMap.get(KEY_PHYSICALID);
    	  strReqDDPDOCID = (String)hmMap.get("from[Reference Document].to.id");
    	  strMDZIPDOCName = (String)hmMap.get("attribute[BOE_MDZipDocName]");
    	  strDDPImportStatus = (String)hmMap.get("attribute[BOE_DDPImportStatus]");
    	  
    	  if(UIUtil.isNotNullAndNotEmpty(strDDPImportStatus) && (strDDPImportStatus.equals("3DXMLImportFailed") || strDDPImportStatus.equals("ImportedSuccessfully") || strDDPImportStatus.equals("RejectDDP"))) {
	    	  MqlUtil.mqlCommand(context, TRIGGER_DOLLER_ONE, OFF);  
	    	  if(UIUtil.isNotNullAndNotEmpty(strReqDDPDOCID)) {
	    		  MqlUtil.mqlCommand(context, "delete bus $1", strReqDDPDOCID);  
	    	  }
	    	  if(UIUtil.isNotNullAndNotEmpty(strMDZIPDOCName)) {
	    		  MqlUtil.mqlCommand(context, "delete bus $1 $2 $3", "Document", strMDZIPDOCName,"-");  
	    	  }
	    	  if(UIUtil.isNotNullAndNotEmpty(strReqID)) {
	    		  MqlUtil.mqlCommand(context, "delete bus $1", strReqID);  
	    	  }
	    	  MqlUtil.mqlCommand(context, TRIGGER_DOLLER_ONE, ON);
	    	  counter = counter + 1;
    	  }
      }
      
      if(counter>0)
    	  output.add("isDataOlderThan180Days",CONSTANT_YES);	
      else
    	  output.add("isDataOlderThan180Days",CONSTANT_NO);
      
    } else {
    	if(counter==0)
    		output.add("isDataOlderThan180Days",CONSTANT_NO);
    }
}

public String getExchangedPartsStatus(Context context) throws Exception {
    JsonObjectBuilder output = Json.createObjectBuilder();
    JsonArrayBuilder jsonArr = Json.createArrayBuilder();
    String sReturn = EMPTY;
    StringList objectSelects = new StringList();
    objectSelects.add(TYPE);
    objectSelects.add(KEY_PHYSICALID);
    objectSelects.add(NAME);
    objectSelects.add(REVISION);
    objectSelects.add(CURRENT);
    objectSelects.add(OWNER);
    objectSelects.add(ORGANIZATION);
    objectSelects.add("attribute[RepoPrivilege]");
    objectSelects.add("attribute[PLMEntity.V_Name]");
    ContextUtil.pushContext(context);
    MapList mlData = DomainObject.findObjects(context, 
            "VPMReference", 
            QUERY_WILDCARD, 
            QUERY_WILDCARD, 
            QUERY_WILDCARD, 
            "vplm", 
            "attribute[RepoPrivilege]!=0 && owner!=resource_user",
            false, 
            objectSelects);
    
    MapList mlFData = new MapList();
    if (!mlData.isEmpty()) {
      jsonArr = getJsonArrayFromMapList(context, mlData); 
      ContextUtil.popContext(context);
    }
    output.add(DATA, jsonArr);
    return output.build().toString();
  }

public String getPublicationDataRoutesInfo(Context context) throws Exception {
    JsonObjectBuilder output = Json.createObjectBuilder();
    JsonArrayBuilder jsonArr = Json.createArrayBuilder();
    String sReturn = EMPTY;
    StringList objectSelects = new StringList();
    objectSelects.add(TYPE);
    objectSelects.add(KEY_PHYSICALID);
    objectSelects.add(NAME);
    objectSelects.add(REVISION);
    objectSelects.add(CURRENT);
    objectSelects.add(SELECT_BOE_TDP_EXCHANGED_STATUS);
    ContextUtil.pushContext(context);
    MapList mlData = DomainObject.findObjects(context, 
        "TDP_PackagePublication", 
        QUERY_WILDCARD, 
        QUERY_WILDCARD, 
        QUERY_WILDCARD, 
        QUERY_WILDCARD, 
        null, 
        false, 
        objectSelects);
    
    MapList mlFData = new MapList();
    Map hmMap = null;
    String strId = null;
    String strRoutes = null;
    String strRoutesTask = null;
    String strRoutesTaskRev = null;
    String strRoutesTaskComment = null;
    String strRoutesTaskOwner = null;
    String strRoutesTaskNameReviComment = EMPTY;
    StringList slRouteName = null;
    StringList slRouteTaskName = null;
    StringList slRouteTaskRevi = null;
    StringList slRouteTaskComments = null;
    StringList slRouteTaskOwner = null;
    DomainObject domObj = null;
    int slRouteNameSize = 0;
    if (!mlData.isEmpty()) {
    	for(int i=0;i<mlData.size();i++) {
    		hmMap = (Map)mlData.get(i);
    		
    		strId = (String)hmMap.get(KEY_PHYSICALID);
    		domObj = DomainObject.newInstance(context, strId);
    		slRouteName = domObj.getInfoList(context, "from[Object Route].to.name");
    		slRouteTaskName = domObj.getInfoList(context, "from[Object Route].to.to[Route Task].from.name");
    		slRouteTaskRevi = domObj.getInfoList(context, "from[Object Route].to.to[Route Task].from.revision");
    		slRouteTaskComments = domObj.getInfoList(context, "from[Object Route].to.to[Route Task].from.attribute[Comments]");
    		slRouteTaskOwner = domObj.getInfoList(context, "from[Object Route].to.to[Route Task].from.owner");
    		
    		if(slRouteName!=null && !slRouteName.isEmpty()) {
	    		slRouteNameSize = slRouteName.size();
	    		if(slRouteNameSize>0) {
	    			strRoutesTaskNameReviComment = EMPTY;
		    		for(int j=0;j<slRouteNameSize;j++) {
		    			strRoutes = (String)slRouteName.get(j);
		    			strRoutesTask = (String)slRouteTaskName.get(j);
		    			strRoutesTaskRev = (String)slRouteTaskRevi.get(j);
		    			strRoutesTaskComment = (String)slRouteTaskComments.get(j);
		    			strRoutesTaskOwner = (String)slRouteTaskOwner.get(j);
		    			if(UIUtil.isNotNullAndNotEmpty(strRoutesTaskComment))
		    				strRoutesTaskNameReviComment += strRoutesTask + " " + strRoutesTaskRev + " : " + strRoutesTaskComment + " by " + (String)PersonUtil.getFullName(context, strRoutesTaskOwner);
		    			else
		    				strRoutesTaskNameReviComment += strRoutesTask + " " + strRoutesTaskRev + " : Task is Pending";
		    			
			    		if(j<slRouteNameSize -1) {
			    			strRoutesTaskNameReviComment += "\n";
			    		}
		    		}
		    		
		    		hmMap.put("RouteName", strRoutes);
		    		hmMap.put("RouteTaskComment", strRoutesTaskNameReviComment);
	    		}
    		}
    		
    		mlFData.add(hmMap);
    	}
    	
      jsonArr = getJsonArrayFromMapList(context, mlFData); 
      ContextUtil.popContext(context);
    }
    output.add(DATA, jsonArr);
    return output.build().toString();
  }

public String getPackagesManifestData(Context context) throws Exception {
    JsonObjectBuilder output = Json.createObjectBuilder();
    JsonArrayBuilder jsonArr = Json.createArrayBuilder();
    String sReturn = EMPTY;
    StringList objectSelects = new StringList();
    objectSelects.add(ID);
    objectSelects.add(TYPE);
    objectSelects.add(KEY_PHYSICALID);
    objectSelects.add(NAME);
    objectSelects.add(REVISION);
    objectSelects.add(OWNER);
    objectSelects.add(CURRENT);
    objectSelects.add(ORIGINATED);
    objectSelects.add(ORGANIZATION);
    objectSelects.add("attribute[PLMEntity.V_Name]");
    objectSelects.add(FROM_BOE_DERIVED_OUTPUT_RELATIONSHIP_TO_PHYSICAL_ID);
    objectSelects.add("relationship[BOEDerivedOutputRelationship]");
    if(context!=null) {
	    MapList mlData = DomainObject.findObjects(context, 
	        "VPMReference,CreateAssembly", 
	        QUERY_WILDCARD, 
	        QUERY_WILDCARD, 
	        QUERY_WILDCARD, 
	        "vplm", 
	        "relationship[BOEDerivedOutputRelationship]==TRUE", 
	        false, 
	        objectSelects);
	    
	    Map hmMap = null;
	    String strPartName = EMPTY;
	    String strPhysicalId = null;
	    StringList slFileFormat = null;
	    DomainObject dobj = null;
	    MapList mlFinal = new MapList();
	    if (!mlData.isEmpty()) {
	    	for(int i=0;i<mlData.size();i++) {
	    		hmMap = (Map)mlData.get(i);
	    		strPhysicalId = (String)hmMap.get(FROM_BOE_DERIVED_OUTPUT_RELATIONSHIP_TO_PHYSICAL_ID);
	    		dobj = DomainObject.newInstance(context, strPhysicalId);
	    		slFileFormat = (StringList)dobj.getInfoList(context, "format.file.format");
	    		if(slFileFormat!=null && slFileFormat.contains(CONSTANT_3DXML) && slFileFormat.contains(STEP))
	    			hmMap.put(FILE_NAME, "3DXML,STEP");
	    		else if(slFileFormat!=null && slFileFormat.contains(CONSTANT_3DXML))
	    			hmMap.put(FILE_NAME, CONSTANT_3DXML);
	    		else if(slFileFormat!=null && slFileFormat.contains(STEP))
	    			hmMap.put(FILE_NAME, STEP);
	    		else
	    			hmMap.put(FILE_NAME, "");
	    		
	    		strPartName += (String)hmMap.get(NAME);
	    		if(i<mlData.size() -1)
	    			strPartName += COMMA;
	    		
	    		mlFinal.add(hmMap);
	    	}
	    	
	      jsonArr = getJsonArrayFromMapList(context, mlFinal,null); 
	    }
	}
    output.add(DATA, jsonArr);
    return output.build().toString();
  }

public JsonArrayBuilder getJsonArrayFromMapList(Context context, MapList mlData, MapList mlDerivedJobData) {
	mlData.addSortKey(NAME, "ascending", "string");
	mlData.sort();
	
	JsonObjectBuilder jsonObject = null;
    JsonArrayBuilder jsonArr = Json.createArrayBuilder();
    Map<?, ?> objMap = null;
    String strValue = null;
    try {
      for (int i = 0; i < mlData.size(); i++) {
        jsonObject = Json.createObjectBuilder();
        objMap = (Map<?, ?>)mlData.get(i);
        for (Map.Entry<?, ?> entry : objMap.entrySet()) {
          String strKey = (String)entry.getKey();
          if (entry.getValue() instanceof StringList) {
            strValue = StringUtil.join((StringList)entry.getValue(), ",");
          } else {
            strValue = checkNullValueforString((String)entry.getValue());
          } 
          if (strKey.equals(OWNER))
            strValue = PersonUtil.getFullName(context, strValue); 
          if(strKey.equals(FROM_BOE_DERIVED_OUTPUT_RELATIONSHIP_TO_PHYSICAL_ID)) {
        	  jsonObject.add("DerivedOutputJobId", "");
          }
          jsonObject.add(strKey, strValue);
        } 
        jsonArr.add(jsonObject);
      } 
    } catch (Exception e) {
      System.out.println("Exception in getJsonArrayFromMapList : {}" + e.getMessage());
    } 
    return jsonArr;
}


public JsonObjectBuilder getJsonArrayFromMap(Context context, Map mapTask) {
	JsonObjectBuilder jsonObject = null;
    Map<?, ?> objMap = null;
    String strValue = null;
    try {
      if (mapTask!=null && !mapTask.isEmpty()) {
        jsonObject = Json.createObjectBuilder();
        objMap = (Map<?, ?>)mapTask;
        for (Map.Entry<?, ?> entry : objMap.entrySet()) {
          String strKey = (String)entry.getKey();
          if (entry.getValue() instanceof StringList) {
            strValue = StringUtil.join((StringList)entry.getValue(), ",");
          } else {
            strValue = checkNullValueforString((String)entry.getValue());
          } 
          if (strKey.equals(OWNER))
            strValue = PersonUtil.getFullName(context, strValue); 
          jsonObject.add(strKey, strValue);
        } 
        
      } 
    } catch (Exception e) {
      System.out.println("Exception in getJsonArrayFromMap : {}" + e.getMessage());
    } 
    return jsonObject;
}

public JsonArrayBuilder getJsonArrayFromMapList(Context context, MapList mlInboxTask) {
    JsonObjectBuilder jsonObject = null;
    JsonArrayBuilder jsonArr = Json.createArrayBuilder();
    Map<?, ?> objMap = null;
    String strValue = null;
    try {
      for (int i = 0; i < mlInboxTask.size(); i++) {
        jsonObject = Json.createObjectBuilder();
        objMap = (Map<?, ?>)mlInboxTask.get(i);
        for (Map.Entry<?, ?> entry : objMap.entrySet()) {
          String strKey = (String)entry.getKey();
          if (entry.getValue() instanceof StringList) {
            strValue = StringUtil.join((StringList)entry.getValue(), ",");
          } else {
            strValue = checkNullValueforString((String)entry.getValue());
          } 
          if (strKey.equals(OWNER))
            strValue = PersonUtil.getFullName(context, strValue); 
          jsonObject.add(strKey, strValue);
        } 
        jsonArr.add(jsonObject);
      } 
    } catch (Exception e) {
      System.out.println("Exception in getJsonArrayFromMapList : {}" + e.getMessage());
    } 
    return jsonArr;
  }
  
 public String checkNullValueforString(String strString) {
    if (strString != null && strString.contains("\007"))
      strString = strString.replaceAll("\007", " , "); 
    return (strString != null) ? strString : EMPTY;
  }
 
 public String getUserPerfLocaleTimeZone(Context context,String strDate,String timeZonePref) throws Exception {
		Locale locale = context.getLocale();
		String strValue = null;
		if(UIUtil.isNotNullAndNotEmpty(timeZonePref))
		{
			TimeZone tz = TimeZone.getTimeZone(timeZonePref);
			double dbMilisecondsOffset = (double)(-1)*tz.getRawOffset();
			double dClientTimeZoneOffset = (new Double(dbMilisecondsOffset/(1000*60*60))).doubleValue();
			int iDateFormat = eMatrixDateFormat.getEMatrixDisplayDateFormat();
			String strInputTime = eMatrixDateFormat.adjustTimeStringForInputFormat("");
			strValue = eMatrixDateFormat.getFormattedDisplayDateTime(context, strDate, true, iDateFormat, dClientTimeZoneOffset, locale);
			
		} else {
			strValue = strDate;
			
		}
		return strValue;
	}
 
 public String readPropertyFromPageFile(Context context) {
		String strReturn = EMPTY;
		try {
			Page pgAdminObj = new Page("spinner.config");
			pgAdminObj.open(context);
			Properties propBOE = new Properties();
			propBOE.load(pgAdminObj.getContentsAsStream(context));
			if (UIUtil.isNotNullAndNotEmpty(propBOE.get("System.3DSpaceCASURL").toString())) {
				strReturn = propBOE.get("System.3DSpaceCASURL").toString();
			}
		} catch (Exception e) {
			
		}
		return strReturn;
	}
 
 public String read3DDasgboardURLFromPageFile(Context context) {
		String strReturn = EMPTY;
		try {
			Page pgAdminObj = new Page("spinner.config");
			pgAdminObj.open(context);
			Properties propBOE = new Properties();
			propBOE.load(pgAdminObj.getContentsAsStream(context));
			if (UIUtil.isNotNullAndNotEmpty(propBOE.get("System.3DDashboardURL").toString())) {
				strReturn = propBOE.get("System.3DDashboardURL").toString();
			}
		} catch (Exception e) {
			
		}
		return strReturn;
	}
 
 public String readPropertyExportPathFromPageFile(Context context) {
		String strReturn = EMPTY;
		try {
			Page pgAdminObj = new Page("BOEJBDTAExportControl.properties");
			pgAdminObj.open(context);
			Properties propBOE = new Properties();
			propBOE.load(pgAdminObj.getContentsAsStream(context));
			if (UIUtil.isNotNullAndNotEmpty(propBOE.get("Info.JBDTA.Export.Path").toString())) {
				strReturn = propBOE.get("Info.JBDTA.Export.Path").toString();
			}
		} catch (Exception e) {
			
		}
		return strReturn;
	}
 
 public String getMDzipDocs(Context context) throws Exception {
	 JsonObjectBuilder output = Json.createObjectBuilder();
	 JsonArrayBuilder jsonArr = Json.createArrayBuilder();
	 StringList busSelect = new StringList(3);
	 busSelect.add(DomainConstants.SELECT_ID);
	 busSelect.add(DomainConstants.SELECT_NAME);
	 busSelect.add(DomainConstants.SELECT_CURRENT);
	 busSelect.add(DomainConstants.SELECT_OWNER);
	 busSelect.add(DomainConstants.SELECT_DESCRIPTION);
	 busSelect.add(DomainConstants.SELECT_ORGANIZATION);
	 busSelect.add(DomainConstants.SELECT_ORIGINATED);
	 busSelect.add(DomainConstants.SELECT_PROJECT);
	 busSelect.add(SELECT_ATTRIBUTE_TITLE);
	 busSelect.add("format.file.name");
	
	 	ContextUtil.pushContext(context);
		String strWhere = DomainConstants.SELECT_DESCRIPTION + " ~~ '*Cameo MDZip*' && policy!=Version";
		MapList mlDoc = DomainObject.findObjects(context,//Logged in User context
							"Document",//Type pattern
						    QUERY_WILDCARD,//namePattern
							QUERY_WILDCARD,//revPattern
							QUERY_WILDCARD,//ownerPattern
							VAULT_ESERVICE_PRODUCTION,//vaultPattern
							strWhere,//whereExpression
							false,//expandType
							busSelect);//objectSelects
		if (!mlDoc.isEmpty()) {
			mlDoc.addSortKey(ORIGINATED, "descending", "date");
			mlDoc.sort();
	    	jsonArr = getJsonArrayFromMapList(context, mlDoc); 
	    	ContextUtil.popContext(context);
	    }
	 output.add(DATA, jsonArr);	
	 return output.build().toString();
}
 
 public String getSSCRiskDocs(Context context) throws Exception {
	 JsonObjectBuilder output = Json.createObjectBuilder();
	 JsonArrayBuilder jsonArr = Json.createArrayBuilder();
	 StringList busSelect = new StringList(3);
	 busSelect.add(DomainConstants.SELECT_ID);
	 busSelect.add(DomainConstants.SELECT_NAME);
	 busSelect.add(DomainConstants.SELECT_CURRENT);
	 busSelect.add(DomainConstants.SELECT_OWNER);
	 busSelect.add(DomainConstants.SELECT_DESCRIPTION);
	 busSelect.add(DomainConstants.SELECT_ORGANIZATION);
	 busSelect.add(DomainConstants.SELECT_ORIGINATED);
	 busSelect.add(DomainConstants.SELECT_PROJECT);
	 busSelect.add(SELECT_ATTRIBUTE_TITLE);
	 busSelect.add("format.file.name");
	 
	 ContextUtil.pushContext(context);
	String strWhere = DomainConstants.SELECT_DESCRIPTION + " ~~ '*Model Data*' && policy!=Version";
	MapList mlDoc = DomainObject.findObjects(context,//Logged in User context
						"Document",//Type pattern
					    QUERY_WILDCARD,//namePattern
						QUERY_WILDCARD,//revPattern
						QUERY_WILDCARD,//ownerPattern
						VAULT_ESERVICE_PRODUCTION,//vaultPattern
						strWhere,//whereExpression
						false,//expandType
						busSelect);//objectSelects
	if (!mlDoc.isEmpty()) {
		mlDoc.addSortKey(ORIGINATED, "descending", "date");
		mlDoc.sort();
    	jsonArr = getJsonArrayFromMapList(context, mlDoc); 
    	ContextUtil.popContext(context);
    }
    output.add(DATA, jsonArr);
	 return output.build().toString();
}
 
public String getConfigurationServerPropertiesValue(Context context) throws Exception {
		String strURL = EnoviaResourceBundle.getProperty(context, BOE_AUTO_FRAME_DISPATCH_CONG_SERVER_URL);
		return invokeRestService(strURL, EMPTY_STRING, GET);
}
	
public String publishOnKafka(Context context, Map<String, String> mpParamMap) throws Exception {
	String strURL = EnoviaResourceBundle.getProperty(context, BOE_AUTO_FRAME_DISPATCH_PUBLISH_KAFKA_URL);
	return invokeRestFileService(strURL, mpParamMap);
}

/**
 * Generic Method for HttpsURLConnection - GET/POST Request
 * 
 * @param sURL
 * @return
 * @throws Exception
 */
public String invokeRestService(String strURL, String strpayload, String strHttpMethod) throws Exception {
	HttpsURLConnection conn = null;
	JSONObject jdocument = new JSONObject();
	LOGGER.info(S_REST_URL, strURL);
	try {
		URL url = new URL(strURL);
		conn = (HttpsURLConnection) url.openConnection();
		conn.setRequestMethod(strHttpMethod);
		
		if(GET.equalsIgnoreCase(strHttpMethod)) {
			conn.setRequestProperty(CONTENT_TYPE, MediaType.APPLICATION_JSON);
			conn.setRequestProperty(ACCEPT, MediaType.APPLICATION_JSON);
		}
		
		
		if(POST.equalsIgnoreCase(strHttpMethod)) {
			conn.setRequestProperty(CONTENT_TYPE, MediaType.APPLICATION_JSON);
			conn.setRequestProperty(ACCEPT, MediaType.APPLICATION_JSON);
			conn.setDoOutput(true);
			OutputStreamWriter writer = new OutputStreamWriter(conn.getOutputStream(), UTF_8);
	        writer.write(strpayload);
	        writer.close();
		}
		
		if (conn.getResponseCode() != 200) {
			throw new RuntimeException(FAILED_HTTP_ERROR_CODE + conn.getResponseCode());
		}
		
		String json = IOUtils.toString(conn.getInputStream(), UTF_8);
		jdocument = new JSONObject(new JSONTokener(json));
		
	} catch (Exception e) {
		LOGGER.error("Exception in invokeRestService : {}", e.getMessage());
		e.printStackTrace();
		throw e;
	} finally {
		if(null!= conn) {
			conn.disconnect();	
		}
	}
	return jdocument.toString();
}

/**
 * Generic Method for HttpsURLConnection - GET/POST Request
 * 
 * @param sURL
 * @return
 * @throws Exception
 */

public String invokeRestFileService(String strURL, Map<String, String> mpParamMap) throws Exception {
	HttpsURLConnection conn = null;
	JSONObject jdocument = new JSONObject();
	LOGGER.info(S_REST_URL, strURL);
	String sKey = null;
	String sValue = null;
	String sFilePath = null;
	String sFileName = null;
	String sKeepOriginalFileName = null;
	File uploadFile = null;
	OutputStream outputStream = null;
	PrintWriter writer = null;
	String sBoundary = BOUNDRY_STARTS_SYMBOL + UUID.randomUUID().toString() + BOUNDRY_STARTS_SYMBOL;
	try {
		URL url = new URL(strURL);
		conn = (HttpsURLConnection) url.openConnection();
		conn.setUseCaches(false);
		conn.setDoOutput(true);
		conn.setDoInput(true);
		conn.setRequestProperty(CONTENT_TYPE, MULTIPART_FORM_DATA_BOUNDARY_EQUALS + sBoundary);
		conn.setRequestProperty(USER_AGENT_CONN, JAVA_AGENT);
		outputStream = conn.getOutputStream();
		writer = new PrintWriter(new OutputStreamWriter(outputStream, UTF_8),true);
		
		sFileName = (String)mpParamMap.get(FILE_NAME);
		sFilePath = (String)mpParamMap.get(FILE_PATH);
		sKeepOriginalFileName = (String)mpParamMap.get(KEEP_ORIGINAL_FILENAME);
		
		LOGGER.info("mpParamMap::::",mpParamMap); 
		LOGGER.info("FileName::::",sFileName); 
		LOGGER.info("FilePath::::",sFilePath); 
		LOGGER.info("sKeepOriginalFileName::::",sKeepOriginalFileName); 
		for (Map.Entry<String, String> set : mpParamMap.entrySet()) {
			sKey = set.getKey();
			sValue = set.getValue();
			if(null!=sKey && sKey.equals(STD_ITEM_FILE) && UIUtil.isNotNullAndNotEmpty(sValue)) {
				uploadFile = new File(sValue);
				uploadFile.setReadable(true, false);
				uploadFile.setExecutable(true, false);
				uploadFile.setWritable(true, false);
				addFilePart(sKey, uploadFile, writer, sFileName, sBoundary, outputStream);
			} else if(null!=sKey && !sKey.equals(FILE_PATH) && !sKey.equals(STD_ITEM_FILE) && !sKey.equals(FILE_NAME)) {
				addFormField(sKey, sValue, writer, sBoundary);
			}
        }
		
		writer.append(LINE_FEED).flush();
		writer.append(TWO_HYPHENS + sBoundary + TWO_HYPHENS).append(LINE_FEED);
        writer.close();
		
		if (conn.getResponseCode() != 200) {
			throw new RuntimeException(FAILED_HTTP_ERROR_CODE + conn.getResponseCode());
		}
		
		String json = IOUtils.toString(conn.getInputStream(), UTF_8);
		jdocument = new JSONObject(new JSONTokener(json));

	} catch (Exception e) {
		e.printStackTrace();
		LOGGER.error("Exception in invokeRestFileService : {}", e.getMessage());
		
	} finally {
		if(null!= conn) {
			try {
				conn.disconnect();
			} catch (Exception e) {
	        	LOGGER.error("Connection disconnect error : {}", e.getMessage());
	        }
			deleteFileAndFolder(sFilePath);
		}
	}
	return jdocument.toString();
}

public void addFormField(String name, String value, PrintWriter  writer, String sBoundary) throws Exception  {
	try {
		writer.append(TWO_HYPHENS + sBoundary).append(LINE_FEED);
		writer.append(CONTENT_DISPOSITION_FORM_DATA + name + CONTENT_CLOSE).append(LINE_FEED);
		writer.append(CONTENT_TYPE_PLAIN_TEXT_CHARSET + UTF_8).append(LINE_FEED);
		writer.append(LINE_FEED);
		writer.append(value).append(LINE_FEED);
		writer.flush();
	} catch (Exception e) {
    	LOGGER.error("Exception in addFormField : {}", e.getMessage());
    }	
}

public void addFilePart(String fieldName, File uploadFile, PrintWriter  writer,String sFileName, String sBoundary,OutputStream outputStream) throws Exception {
	try {
		writer.append(TWO_HYPHENS + sBoundary).append(LINE_FEED);
		writer.append(CONTENT_DISPOSITION_FORM_DATA + fieldName + CONTENT_CLOSE + FILE_NAME_EQUALS + sFileName + CONTENT_CLOSE).append(LINE_FEED);
		writer.append(CONTENT_TYPE_FILE + COL_SYMBOL + URLConnection.guessContentTypeFromName(sFileName)).append(LINE_FEED);
		writer.append(CONTENT_TRANSFER_ENCODING_BINARY).append(LINE_FEED).append(LINE_FEED);
		writer.flush();
		FileInputStream inputStream = new FileInputStream(uploadFile);
        byte[] buffer = new byte[4096];
        int bytesRead = -1;
        while ((bytesRead = inputStream.read(buffer)) != -1) {
            outputStream.write(buffer, 0, bytesRead);
        }
        outputStream.flush();
        inputStream.close();
        writer.append(LINE_FEED);
        writer.flush();     
	} catch (Exception e) {
    	LOGGER.error("Exception in addFilePart : {}", e.getMessage());
    }
}

/**
 * Method to create DDP Import Request data
 * @param context
 * @param mpParamMap
 * @return String
 */
public String createDDPImportRequestedData(Context context , Map<String, String> mpParamMap)  throws Exception {
	JsonObjectBuilder output = Json.createObjectBuilder();
	String strFilePath = null;
	String strFileName = null;
	String stdItemFile = null;
	String strAction = null;
	String strVCPAppName = null;
	File fSupName = null;
	String senderKeyRefFinal = EMPTY;
	String senderOrgNameFinal = EMPTY;
	String strConsumAppNamesMissing = EMPTY;
	String strSourceFileMissing = EMPTY;
	try {
		ContextUtil.startTransaction(context, true);
		System.out.println("paramMap : {} "+mpParamMap);
		strFilePath = (String)mpParamMap.get(FILE_PATH);
		strFileName = (String)mpParamMap.get(FILE_NAME);
		stdItemFile = (String)mpParamMap.get("stdItemFile");
		if(mpParamMap.containsKey("action")) {
			strAction = (String)mpParamMap.get("action");
			fSupName = new File(strFilePath+File.separator+strFileName);
		}
		
		String strObjNmae = null;
		String strCounterId = null;
		String strReqId = null;
		String strCounterAutoNamingValue = null;
		DomainObject dObj = null;
		Map hmMap = null;
		StringList objectSelects = new StringList();
		objectSelects.add(ID);
		objectSelects.add(NAME);
		objectSelects.add(VPLM_COUNTER_ATTR);
		ContextUtil.pushContext(context);
		MapList mlVPLMCounter = DomainObject.findObjects(context,//Logged in User context
				TYPE_VPLM_COUNTER,//Type pattern
				VPLM_DDP_IMPORT_COUNTER_NAME,//namePattern
				VPLM_COUNTER_REV,//revPattern
				QUERY_WILDCARD,//ownerPattern
				VPLM_COUNTER_VAULT,//vaultPattern
				null,//whereExpression
				false,//expandType
				objectSelects);//objectSelects	
		
		if(mlVPLMCounter!=null && !mlVPLMCounter.isEmpty()) {
			hmMap = (Map)mlVPLMCounter.get(INT_ZERO);
			strCounterId = (String)hmMap.get(ID);
			dObj = DomainObject.newInstance(context, strCounterId);
			strCounterAutoNamingValue = (String)hmMap.get(VPLM_COUNTER_ATTR);
		} else {
			strCounterId = createImportDDPObject(context,TYPE_VPLM_COUNTER,VPLM_DDP_IMPORT_COUNTER_NAME,VPLM_COUNTER_REV,VPLM_COUNTER_VAULT,VPLM_COUNTER_POLICY);
			dObj = DomainObject.newInstance(context, strCounterId);
			dObj.setAttributeValue(context, VPLM_COUNTER_ATTR_NAME, "1");
			strCounterAutoNamingValue = dObj.getAttributeValue(context, VPLM_COUNTER_ATTR_NAME);
		}
		
		strObjNmae = getAutoName(context,PREFIX_DDP_REQUESTED_NAME,strCounterAutoNamingValue,dObj);
		
		String DocumentPolicyAdminAlias = FrameworkUtil.getAliasForAdmin(context,POLICY, TYPE_DOCUMENT_POLICY, true);
		String TYPE_NAME_GENERATOR_DOCUMENT = FrameworkUtil.getAliasForAdmin(context,TYPE, TYPE_DOCUMENT,true);
		String strDocObjectId = FrameworkUtil.autoName(context,TYPE_NAME_GENERATOR_DOCUMENT,DocumentPolicyAdminAlias);
		DomainObject OOTBDO = DomainObject.newInstance(context, strDocObjectId);
		Map attrMapForOOTB = new HashMap();
		attrMapForOOTB.put(KEY_TITLE,strFileName);
		OOTBDO.setAttributeValues(context,attrMapForOOTB);
		OOTBDO.setDescription(context, strObjNmae+PIPE+strFileName);
		OOTBDO.checkinFile(context, true, false, EMPTY, FORMAT_GENERIC, strFileName, strFilePath);
		
		DomainObject ActiveDocDOM = DomainObject.newInstance(context);
		String strActiveDocName= UUID.randomUUID().toString();
		ActiveDocDOM.createObject(context, TYPE_DOCUMENT, strActiveDocName, DomainConstants.EMPTY_STRING, TYPE_DOCUMENT_VERSION_POLICY, VAULT_ESERVICE_PRODUCTION);
		ActiveDocDOM.setAttributeValues(context, attrMapForOOTB);
		ActiveDocDOM.setDescription(context, strObjNmae+PIPE+strFileName);
		
		DomainRelationship.connect(context, OOTBDO, REL_ACTIVE_VERSION, ActiveDocDOM);
		DomainRelationship.connect(context, OOTBDO, REL_LATEST_VERSION, ActiveDocDOM);
		ContextUtil.pushContext(context);
		MqlUtil.mqlCommand(context, TRIGGER_DOLLER_ONE, OFF);
		OOTBDO.promote(context);
		ContextUtil.commitTransaction(context);
		MqlUtil.mqlCommand(context, TRIGGER_DOLLER_ONE, ON);
		strVCPAppName = MqlUtil.mqlCommand(context, "temp que bus $1 $2 $3 where $4 select $5 dump", "AppDefinition", QUERY_WILDCARD, QUERY_WILDCARD, "attribute[App Name]=='Supplier Collaboration'" , NAME);
		ContextUtil.popContext(context);
		
		strReqId = createImportDDPObject(context,TYPE_BOE_DDP_IMPORT_REQUESTED_DATA,strObjNmae,TYPE_BOE_DDP_IMPORT_REQUESTED_REV,VAULT_ESERVICE_PRODUCTION,POLICY_ISSUE);
		String strGroupName = null;
		String strGroupId = null;
		Map mapApprover = null;
		objectSelects.add(DomainConstants.SELECT_ID);
		objectSelects.add(SELECT_ATTRIBUTE_TITLE);
		String strWhere = "attribute[Title] == 'SDDP JBDTA USER GROUP"+"'";
		MapList mlUserGroup = DomainObject.findObjects(context,//Logged in User context
							"Group",//Type pattern
							DomainConstants.QUERY_WILDCARD,//namePattern
							DomainConstants.QUERY_WILDCARD,//revPattern
							DomainConstants.QUERY_WILDCARD,//ownerPattern
							VAULT_ESERVICE_PRODUCTION,//vaultPattern
							strWhere,//whereExpression
							false,//expandType
							objectSelects);//objectSelects
		
		if(mlUserGroup!=null && !mlUserGroup.isEmpty()){
			for(int j =0;j<mlUserGroup.size();j++)
			{				
				mapApprover = (Map)mlUserGroup.get(j);
				strGroupName = (String)mapApprover.get(SELECT_ATTRIBUTE_TITLE);
				strGroupId = (String)mapApprover.get(ID);
				DomainRelationship.connect(context, DomainObject.newInstance(context, strReqId), REL_TECHNICAL_ASSIGNEE, DomainObject.newInstance(context, strGroupId));
			}
		}
		
		Map paramMap = new HashMap();
		Map attributes 	= new HashMap(4);
		Map paramTempMap = new HashMap();
		readSupManifestFileToAttributeValue(context,stdItemFile,strFilePath,paramMap,attributes,strFileName,paramTempMap,strCounterAutoNamingValue,strReqId);
		
		String sFinalManifestName = (String)paramTempMap.get("sFinalManifestName");
		int slManifestNamesSize = Integer.parseInt((String)paramTempMap.get("sManifestNamesSize"));
		strSourceFileMissing = 	(String)paramTempMap.get("strSourceFileMissing");
		strConsumAppNamesMissing = 	(String)paramTempMap.get("strConsumAppNamesMissing");
		attributes.put("BOE_DDPImportStatus", "Create");
		
		dObj = DomainObject.newInstance(context, strReqId);
		dObj.setAttributeValues(context, attributes);
		dObj.promote(context);
		DomainRelationship.connect(context, dObj, "Reference Document", OOTBDO);
		notifyUserForSupplierDDPImportReview(attributes,strObjNmae,context,strVCPAppName,strConsumAppNamesMissing,strSourceFileMissing,sFinalManifestName,slManifestNamesSize);
		dObj.promote(context);
		File fileInput = new File(strFilePath+"/Input_Request_Data.txt");
		StringBuilder sb = new StringBuilder();
		sb.append(dObj.getInfo(context, TYPE));
		sb.append(PIPE);
		sb.append(dObj.getInfo(context, NAME));
		sb.append(PIPE);
		sb.append(dObj.getInfo(context, REVISION));
		sb.append(PIPE);
		sb.append(dObj.getInfo(context, KEY_PHYSICALID));
		
		try (BufferedWriter writer = new BufferedWriter(new FileWriter(fileInput))) {
		    writer.append(sb);
	    }
		
		OOTBDO.checkoutFile(context, false, FORMAT_GENERIC, strFileName, strFilePath);
		unzip(stdItemFile, strFilePath);
		File fileZip = new File(stdItemFile);
		if(fileZip!=null && fileZip.isFile() && fileZip.exists())
			fileZip.delete();
		
	     Path sourceDir = Paths.get(strFilePath);
		 // Ensure zipFile points to the right path
		 Path zipFile = Paths.get(strFilePath + File.separator + strFileName);
	
		 try (ZipOutputStream zs = new ZipOutputStream(Files.newOutputStream(zipFile))) {
		     try (Stream<Path> paths = Files.walk(sourceDir)) { // Wrapped in try-with-resources to prevent memory leaks
		         paths
		             .filter(path -> !path.equals(sourceDir))    // 1. Skip the root directory itself
		             .filter(path -> !path.equals(zipFile))      // 2. Skip the ZIP file being created
		             .forEach(path -> {
		                 // Uniformly format paths for ZIP standard (using forward slashes)
		                 String entryName = sourceDir.relativize(path).toString().replace(STR_BACKSLASH, FORWARD_SLASH);
		                 
		                 try {
		                     if (Files.isDirectory(path)) {
		                         // 3. Add directory entries (must end with '/')
		                         zs.putNextEntry(new ZipEntry(entryName + FORWARD_SLASH));
		                         zs.closeEntry();
		                     } else {
		                         // 4. Add file entries
		                         ZipEntry zipEntry = new ZipEntry(entryName);
		                         zs.putNextEntry(zipEntry);
		                         Files.copy(path, zs);
		                         zs.closeEntry();
		                     }
		                 } catch (IOException e) {
		                     System.err.println("Failed to add path to zip: " + path);
		                     e.printStackTrace();
		                 }
		             });
		     }
		 } catch (IOException e) {
		     e.printStackTrace();
		 }
	    
	    System.out.println(ZIP_FILE_CREATED_AT + zipFile);
	    OOTBDO.checkinFile(context, true, false, EMPTY, FORMAT_GENERIC, strFileName, strFilePath);
		output.add(KEY_SUCCESS,"Successfully DDP Import Review request : "+ strObjNmae + HAS_CREATED);
		
	}
	catch ( Exception e) {
		ContextUtil.abortTransaction(context);
		LOGGER.error("Failed to create DDP Import Review request : " + e.getMessage());
		output.add(KEY_ERROR, e.getMessage());
		e.printStackTrace();
	}
	
	
	if(UIUtil.isNotNullAndNotEmpty(strAction) && strAction.equals("ImportSupplierDDP")) {
		if(fSupName.isFile() && fSupName.exists()) {
			System.out.println("SupNamePath:::"+fSupName.getAbsolutePath());
			System.out.println("SupNameDeletedFile:::"+fSupName.getName());
			fSupName.delete();
		}
	}
		
	deleteFileAndFolder(strFilePath);
	
	return output.build().toString();
}

private void readSupManifestFileToAttributeValue(Context context,String stdItemFile, String strFilePath, Map paramMap, Map attributes,String strFileName,Map paramTempMap,String strCounterAutoNamingValue,String strReqId) throws Exception {
	
	unzip(stdItemFile, strFilePath);
	File fileZip = new File(stdItemFile);
	if(fileZip!=null && fileZip.isFile() && fileZip.exists())
		fileZip.delete();
	
	List<File> lFileList = getListOfFilesFromFolder(strFilePath);
	String sFileSName = EMPTY;
	String sFileMName = EMPTY;
	String sFinalManifestName = EMPTY;
	int slManifestNamesSize= 0;
	String strSourceFileMissing = EMPTY;
	String strConsumAppNamesMissing = EMPTY;
	attributes.put("BOE_DDPImportFileName", strFileName);
	attributes.put("BOE_DDPManifestFileNames", sFileMName);
	attributes.put("BOE_DDPSourceFileNames", sFileSName);
	attributes.put("BOE_DDPImportProject", "");
	attributes.put("BOE_DDPSenderOrganization", "");
	attributes.put("BOE_DDPSenderOrganizationNumber", "");
	if ((lFileList != null)&& (lFileList.size() > 0)) {
		for (File file : lFileList) {
			sFileMName = file.getName();
			if(sFileMName!=null && sFileMName.contains(XML_EXTENSION) && file.exists() && !file.isDirectory()) {
				if(UIUtil.isNullOrEmpty(sFinalManifestName)) {
					sFinalManifestName = sFileMName;
					attributes.put("BOE_DDPManifestFileNames", sFinalManifestName);
				} else {
					sFinalManifestName = sFinalManifestName + "," + sFileMName;
					attributes.put("BOE_DDPManifestFileNames", sFinalManifestName);
				}
			}
		}
	}
	
	lFileList = getListOfFilesFromFolder(strFilePath+"/sources");
	String sFinalSourceName = EMPTY;
	if ((lFileList != null)&& (lFileList.size() > 0)) {
		for (File file : lFileList) {
			sFileSName = file.getName();
			paramMap = new HashMap();
			if(sFileSName!=null && (sFileSName.contains(EXT_SMALL_3DXML) || sFileSName.contains(EXT_STPX) || sFileSName.contains(EXT_STP) || sFileSName.contains(EXT_STEP) || sFileSName.contains(EXT_STEPX) || sFileSName.contains(MDZIP_EXTENSION) || sFileSName.contains(EXT_SMALL_ZIP)) && file.exists() && !file.isDirectory()) {
				sFinalSourceName = (String) attributes.get("BOE_DDPSourceFileNames");
				if(UIUtil.isNullOrEmpty(sFinalSourceName))
					attributes.put("BOE_DDPSourceFileNames", sFileSName);
				else {
					sFinalSourceName = sFinalSourceName + "," + sFileSName;
					attributes.put("BOE_DDPSourceFileNames", sFinalSourceName);
				}
				
				if(sFileSName!=null && sFileSName.contains(MDZIP_EXTENSION)) {
					paramMap.put("stdItemFile", strFilePath+"/sources/"+sFileSName);  
                    paramMap.put(FILE_PATH, strFilePath+"/sources");
                    paramMap.put(FILE_NAME, sFileSName);
                    paramMap.put(TITLE, "Supplier Shared MDZip-"+sFileSName);
                    paramMap.put(KEY_REQUESTING_USER, (String)PersonUtil.getFullName(context, (String)context.getUser()));
                    paramMap.put(KEY_MSOSA_MODEL_TYPE, "");
                    paramMap.put(TITLE, "Supplier Shared MDZip-"+sFileSName);
                    paramMap.put(TYPE_CONTAINS, TYPE_MDZIP);
				} else if(sFileSName!=null && sFileSName.contains(EXT_SMALL_ZIP) && !sFileSName.contains("prd-")) {
					paramMap.put("stdItemFile", strFilePath+"/sources/"+sFileSName);  
                    paramMap.put(FILE_PATH, strFilePath+"/sources");
                    paramMap.put(FILE_NAME, sFileSName);
                    paramMap.put(TITLE, "Supplier Shared Model Data -"+sFileSName);
                    paramMap.put(KEY_REQUESTING_USER, (String)PersonUtil.getFullName(context, (String)context.getUser()));
                    paramMap.put(KEY_MSOSA_MODEL_TYPE, "");
                    paramMap.put(TITLE, "Supplier Shared MDZip-"+sFileSName);
                    paramMap.put(TYPE_CONTAINS, "SSCRisk");
				}
			}
			
			if(paramMap!=null && !paramMap.isEmpty()) {
				paramMap.put("ddpImportRequestId", strReqId);
				paramMap.put(TYPE, TYPE_DDP_IMPORT_REQUEST);
				postRequestToCreateMDzipDocument(context , paramMap);
				attributes.put(BOE_MDZIP_DOC_NAME, paramMap.get(BOE_MDZIP_DOC_NAME));
			}
		}
	}
	
	attributes.put(ATTRIBUTE_TITLE, "Supplier DDP -"+Integer.parseInt(strCounterAutoNamingValue));
	//attributes.put(ATTRIBUTE_ISSUE_EXT_DISPOSITION, ATTR_DISPOSITION_ONHOLD);
	if(UIUtil.isNotNullAndNotEmpty(sFinalManifestName)) {
		attributes.put("BOE_ConsumingApplication", "");
		StringList slManifestNames = FrameworkUtil.split(sFinalManifestName, ",");
		slManifestNamesSize= slManifestNames.size();
		String strConsumAppNamesFinal = EMPTY;
		String strManifestName = EMPTY;
		for(int ixml = 0;ixml<slManifestNamesSize; ixml++) {
			strManifestName = (String)slManifestNames.get(ixml);
			
			File xmlFile = new File(strFilePath+FORWARD_SLASH+strManifestName);
	        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
	        DocumentBuilder builder = factory.newDocumentBuilder();
	        Document doc = builder.parse(xmlFile);
	        doc.getDocumentElement().normalize();
	        
	        // Use XPath to find all ConsumingApplication nodes
            XPath xpath = XPathFactory.newInstance().newXPath();
            NodeList nodes = (NodeList) xpath.evaluate(
                "//ConsumingApplication",
                doc,
                XPathConstants.NODESET
            );
            
            String strConsumAppNames = EMPTY;
            String value = null;
            if (nodes.getLength() == 0) {
                System.out.println("No ConsumingApplication nodes found.");
                strConsumAppNamesMissing = strManifestName;
                
                if(UIUtil.isNullOrEmpty(strConsumAppNamesMissing)) {
                	strConsumAppNamesMissing = strManifestName;	
                }
                else {
                	strConsumAppNamesMissing = strConsumAppNamesMissing + "," +strManifestName;
                }
                
            } else {
                System.out.println("Found " + nodes.getLength() + " ConsumingApplication node(s):");
                for (int i = 0; i < nodes.getLength(); i++) {
                    value = nodes.item(i).getTextContent().trim();
                    
                    if(UIUtil.isNullOrEmpty(strConsumAppNames) && UIUtil.isNotNullAndNotEmpty(value)) {
                    	strConsumAppNames += value;
                    } else if(UIUtil.isNotNullAndNotEmpty(strConsumAppNames) && UIUtil.isNotNullAndNotEmpty(value) && !strConsumAppNames.contains(value)) {
                    	
                    	strConsumAppNames += "," + value;
                    }
                    
                    
                    System.out.println("  [" + (i + 1) + "] " + value);
                }
                
                
                if(UIUtil.isNullOrEmpty(strConsumAppNamesFinal)) {
                	strConsumAppNamesFinal = strConsumAppNames;
                	attributes.put("BOE_ConsumingApplication", strConsumAppNamesFinal);
                }
                else {
                	strConsumAppNamesFinal = strConsumAppNamesFinal + "," +strConsumAppNames;
                	attributes.put("BOE_ConsumingApplication", strConsumAppNamesFinal);
                }
            }
            
            DocumentBuilderFactory dbFactory = DocumentBuilderFactory.newInstance();
	        dbFactory.setNamespaceAware(true);
	        DocumentBuilder dBuilder = dbFactory.newDocumentBuilder();
	        
	        Document docSources = dBuilder.parse(xmlFile);
	        docSources.getDocumentElement().normalize();
	        
	        // Find the <Sources> node (direct search, namespace wildcard)
	        NodeList sourcesList = docSources.getElementsByTagNameNS(QUERY_WILDCARD, SOURCES);
            
            if (sourcesList.getLength() == 0) {
                System.out.println("  No <Sources> elements found.");
            }
            else {
      
            	Element sourcesElement = (Element) sourcesList.item(0);
            	// Iterate only direct children of <Sources>
                NodeList children = sourcesElement.getChildNodes();
                int sourceIndex = 1;

                for (int i = 0; i < children.getLength(); i++) {
                    Node child = children.item(i);

                    // Only process direct <Source> element children
                    if (child.getNodeType() == Node.ELEMENT_NODE
                            && child.getLocalName().equals(STR_SOURCE)) {

                        Element source = (Element) child;

                        // Get dc:identifier directly inside this <Source>
                        NodeList identifiers = source.getElementsByTagNameNS(
                            "http://purl.org/dc/elements/1.1/", TITLE
                        );

                        value = (identifiers.getLength() > 0)
                            ? identifiers.item(0).getTextContent().trim()
                            : "(not found)";

                        System.out.println("  Source [" + sourceIndex + "] title: " + value);
                        sourceIndex++;
                        
                        strSourceFileMissing = checkSourceFile(lFileList,value,strSourceFileMissing);
                    }
                }

                if (sourceIndex == 1) {
                    System.out.println("  No <Source> elements found under <Sources>.");
                }
			}
	
	        String projectKeyRef = null;
            NodeList messageList = doc.getElementsByTagName(MESSAGE);
            if (messageList != null && messageList.getLength() > 0) {
                Element message = (Element) messageList.item(0);
                System.out.println("Element Name::::"+message.getNodeName());
                
                NodeList projectList = message.getElementsByTagName(PROJECT);
                if (projectList != null && projectList.getLength() > 0) {
                    Element project = (Element) projectList.item(0);
                    System.out.println("Element Name::::"+project.getNodeName());
                    if (project.hasAttribute(KEY_REF)) {
                        projectKeyRef = project.getAttribute(KEY_REF);
                        System.out.println("projectKeyRef::::"+projectKeyRef);
                        attributes.put("BOE_DDPImportProject", projectKeyRef);
                    }
                }
            }
            
            paramTempMap.put("sFinalManifestName", sFinalManifestName);
        	paramTempMap.put("sManifestNamesSize", String.valueOf(slManifestNamesSize));
        	paramTempMap.put("strSourceFileMissing", strSourceFileMissing);
        	paramTempMap.put("strConsumAppNamesMissing", strConsumAppNamesMissing);
        	
        	Map<String,String> hmOrgNameNumber = getORGNameAndNumber();
			
			String senderKeyRef = null;
			String senderKeyRefFinal = null;
			String senderOrgNameFinal = null;
            NodeList envelopeList = doc.getElementsByTagName(ENVELOPE);
            if (envelopeList != null && envelopeList.getLength() > 0) {
                Element envelope = (Element) envelopeList.item(0);
                NodeList senderList = envelope.getElementsByTagName(SENDER);
                if (senderList != null && senderList.getLength() > 0) {
                    Element sender = (Element) senderList.item(0);
                    if (sender.hasAttribute(KEY_REF)) {
                        senderKeyRef = sender.getAttribute(KEY_REF);
                        
                        if(UIUtil.isNotNullAndNotEmpty(senderKeyRef)) {
                        	senderKeyRef = senderKeyRef.replace(ORG_PREFIX, "");
                        	System.out.println("senderKeyRef::::"+senderKeyRef);
                        	
                        	if(UIUtil.isNullOrEmpty(senderKeyRefFinal)) {
                        		senderKeyRefFinal = senderKeyRef;
                        		attributes.put("BOE_DDPSenderOrganization", senderKeyRefFinal);
                        		senderOrgNameFinal = (String)hmOrgNameNumber.get(senderKeyRef);
                        		attributes.put("BOE_DDPSenderOrganizationNumber", senderOrgNameFinal);
                        	} else {
                        		senderKeyRefFinal += "," + senderKeyRef;
                        		attributes.put("BOE_DDPSenderOrganization", senderKeyRefFinal);
                        		senderOrgNameFinal += "," + (String)hmOrgNameNumber.get(senderKeyRef);
                        		attributes.put("BOE_DDPSenderOrganizationNumber", senderOrgNameFinal);
                        	}
        	            }
                    }
                }
            }
            
            paramTempMap.put("senderOrgNameFinal", senderOrgNameFinal);
            paramTempMap.put("senderKeyRefFinal", senderKeyRefFinal);
            
        
		}
        
	}

	
}

private String checkSourceFile(List<File> lFileList, String value, String strSourceFileMissing) throws Exception {
	String strFileMissing = EMPTY;
	String strNotFound = "(not found)";
	String sFileSName = null;
	
	boolean fExits = false;
	if ((lFileList != null)&& (lFileList.size() > 0)) {
		for (File file : lFileList) {
			sFileSName = file.getName();
			if(UIUtil.isNotNullAndNotEmpty(sFileSName) && value.equalsIgnoreCase(sFileSName)) {
				fExits = true;
			}
		}
		
		if(UIUtil.isNotNullAndNotEmpty(value) && !value.equalsIgnoreCase(strNotFound) && UIUtil.isNullOrEmpty(strSourceFileMissing) && !fExits) {
			strFileMissing = value;
		} else if(UIUtil.isNotNullAndNotEmpty(value) && !value.equalsIgnoreCase(strNotFound) && UIUtil.isNotNullAndNotEmpty(strSourceFileMissing) && !fExits) {
			strFileMissing = strSourceFileMissing + "," + value;
		}
		
	}
	
	return strFileMissing;
}

private void notifyUserForSupplierDDPImportReview(Map attributes,String strObjNmae,Context context, String strVCPAppName,String strConsumAppNamesMissing,String strSourceFileMissing,String sFinalManifestName,int slManifestNamesSize) throws Exception {
	
	StringList slVCPName = null;
	if(UIUtil.isNotNullAndNotEmpty(strVCPAppName))
		slVCPName = FrameworkUtil.split(strVCPAppName, ",");
	
	String subject = "Supplier - "+(String)attributes.get("BOE_DDPSenderOrganization")+ ", has shared the DDP package on MFTS.";
	String strProject = (String) attributes.get("BOE_DDPImportProject");
	String strConsApp = (String) attributes.get("BOE_ConsumingApplication");
	Date now = new Date();
    SimpleDateFormat sdf = new SimpleDateFormat("yyyy/MM/dd hh:mm:ss a", Locale.ENGLISH);
    String formatted = sdf.format(now);
    String strHostName = readPropertyFromPageFile(context);
    String strDashboard = null;
    if(slVCPName!=null && !slVCPName.isEmpty())
    	strDashboard = read3DDasgboardURLFromPageFile(context) +"/#app:"+(String)slVCPName.get(slVCPName.size()-1);
    else
    	strDashboard = read3DDasgboardURLFromPageFile(context);
    
    String strOnwer = context.getUser();
    String toDLName = EMPTY;
    StringList slOrgNum = FrameworkUtil.split((String)attributes.get("BOE_DDPSenderOrganizationNumber"), PIPE); 
        
 // Build HTML body matching the email template design
    String htmlBody = "<html><body style=\"margin:0;padding:0;font-family:Arial,Helvetica,sans-serif;color:#222;background:#f4f4f4;\">"

        // ===== Outer container =====
        + "<table width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" style=\"background:#f4f4f4;\">"
        + "<tr><td align=\"center\" style=\"padding:20px 0;\">"
        + "<table width=\"800\" cellpadding=\"0\" cellspacing=\"0\" style=\"background:#ffffff;border:1px solid #ddd;border-radius:6px;overflow:hidden;\">"

        // ===== Dark teal header banner =====
        + "<tr>"
        + "<td style=\"background:#1a5276;padding:30px 40px 25px 40px;\">"
        +   "<span style=\"display:inline-block;background:#1a3c5e;color:#fff;font-size:12px;font-weight:700;"
        +     "padding:4px 12px;border-radius:3px;letter-spacing:1px;\">"
        +     "&#9670; 3DEXPERIENCE"
        +   "</span>"
        +   "<h1 style=\"color:#ffffff;font-size:28px;font-weight:700;margin:15px 0 5px 0;\">"
        +     "Supplier Collaboration DDP Review Email Notification"
        +   "</h1>"
        +   "<p style=\"color:#a8c6d8;font-size:14px;margin:0;\">"
        +     "Automated Data Package Exchange Report"
        +   "</p>"
        + "</td>"
        + "</tr>"

        // ===== Green success callout =====
        + "<tr>"
        + "<td style=\"padding:20px 40px 10px 40px;\">"
        +   "<table cellpadding=\"0\" cellspacing=\"0\" style=\"background:#f0f0f0;border-radius:4px;\">"
        +   "<tr>"
        +     "<td style=\"background:#28a745;width:40px;text-align:center;vertical-align:middle;"
        +       "border-radius:4px 0 0 4px;\">"
        +       "<span style=\"color:#fff;font-size:20px;font-weight:bold;\">&#10003;</span>"
        +     "</td>"
        +     "<td style=\"padding:10px 16px;font-size:14px;font-weight:600;color:#333;\">"
        +       "Supplier - " + htmlEscape((String) attributes.get("BOE_DDPSenderOrganization")) + ", has shared the DDP package on MFTS."
        +     "</td>"
        +   "</tr>"
        +   "</table>"
        + "</td>"
        + "</tr>"

        // ===== Received message =====
        + "<tr>"
        + "<td style=\"padding:10px 40px 5px 40px;\">"
        +   "<p style=\"font-size:14px;color:#333;margin:0;\">"
        +     "Received the Supplier DDP Package File successfully on MFTS"
        +   "</p>"
        + "</td>"
        + "</tr>"

        // ===== Main data table =====
        + "<tr>"
        + "<td style=\"padding:15px 40px 20px 40px;\">"
        +   "<table width=\"100%\" cellpadding=\"0\" cellspacing=\"0\""
        +     " style=\"border-collapse:collapse;font-size:14px;border:1px solid #ddd;\">"
        +     row("Operation Name", "Import Supplier DDP", null)
        +     row("DDP File Name", (String) attributes.get("BOE_DDPImportFileName"), null)
        +     row("DDP Manifest File Name", (String) attributes.get("BOE_DDPManifestFileNames"), null)
        +     row("DDP Source File Names", (String) attributes.get("BOE_DDPSourceFileNames"), null);

    // Consuming Application — red if missing
    if (UIUtil.isNullOrEmpty((String) attributes.get("BOE_ConsumingApplication"))) {
        htmlBody += row("DDP Consuming Application Names",
            "Consuming Application is not present on package manifest xml.", "red");
    } else {
        htmlBody += row("DDP Consuming Application Names",
            (String) attributes.get("BOE_ConsumingApplication"), null);
    }

    htmlBody += row("Time of Request Created", formatted, null)
        + row("DDP Review Request Name", strObjNmae, null)
        + row("Sender's Organization Name",
            (String) attributes.get("BOE_DDPSenderOrganization") + " - " + (String) slOrgNum.get(0), null)
        + row("Sender's Organization Number", (String) slOrgNum.get(1), null)
        + row("Receiver's Organization Name", "Boeing - The Boeing Company", null)
        + row("Receiver's Organization Number", "81205", null)
        + row("3DX Environment", strHostName, null)
        + row("Download DDP Package", "From VCP App - View Imported Supplier Digital Data Package Table", null)

        // Download Link row with hyperlink
        + "<tr>"
        +   "<td style=\"padding:10px 14px;border:1px solid #ddd;background:#f7f7f7;"
        +     "font-weight:600;width:35%;vertical-align:top;\">"
        +     htmlEscape("Download Link")
        +   "</td>"
        +   "<td style=\"padding:10px 14px;border:1px solid #ddd;\">"
        +     "<a href=\"" + strDashboard + "\" target=\"_blank\""
        +       " style=\"color:#1a5276;text-decoration:underline;\">Supplier DDP Package</a>"
        +   "</td>"
        + "</tr>"

        +   "</table>"  // end main data table
        + "</td>"
        + "</tr>";

    // ===== Missing info warning table (conditional) =====
    if (UIUtil.isNotNullAndNotEmpty(strConsumAppNamesMissing)
            || UIUtil.isNotNullAndNotEmpty(strSourceFileMissing)
            || (UIUtil.isNotNullAndNotEmpty(sFinalManifestName) && slManifestNamesSize > 1)) {

        htmlBody += "<tr>"
            + "<td style=\"padding:5px 40px 20px 40px;\">"
            +   "<p style=\"font-size:14px;color:#333;\">"
            +     "Shared Supplier DDP Package has not below information on manifest xml files."
            +   "</p>"
            +   "<table width=\"100%\" cellpadding=\"0\" cellspacing=\"0\""
            +     " style=\"border-collapse:collapse;font-size:14px;border:1px solid #ddd;\">";

        if (UIUtil.isNotNullAndNotEmpty(strConsumAppNamesMissing)) {
            htmlBody += row("Missing Consuming Application",
                "Consuming Application is not present on " + strConsumAppNamesMissing
                + " package manifest xml.", "red");
        }
        if (UIUtil.isNotNullAndNotEmpty(strSourceFileMissing)) {
            htmlBody += row("Missing Source Files", strSourceFileMissing, "red");
        }
        if (UIUtil.isNotNullAndNotEmpty(sFinalManifestName) && slManifestNamesSize > 1) {
            htmlBody += row("Multiple Package Manifest Files", sFinalManifestName, "red");
        }

        htmlBody += "</table>"
            + "</td>"
            + "</tr>";

        toDLName = "ext-jbdta-datatransfernotification@ml.jaxa.jp";
    } else {
        toDLName = EMPTY;
    }

    // ===== Footer disclaimer =====
    htmlBody += "<tr>"
        + "<td style=\"padding:10px 40px 25px 40px;\">"
        +   "<p style=\"margin:0 0 4px;font-size:12px;color:#e53935;font-weight:bold;font-style:italic;\">&#9888;"
        +     "Please do not reply to this email. This is 3DX PLM VCP App System generated email."
        +   "</p>"
        + "</td>"
        + "</tr>"

        + "</table>"  // end inner white container
        + "</td></tr>"
        + "</table>"  // end outer background table
        + "</body></html>";
    
    
    
    
	
    
    if(strProject!=null && strProject.contains("APQA") && toDLName.isEmpty())
    	toDLName = "DL-JBDTA_Boeing_APQP@exchange.boeing.com";
    else if(strProject!=null && strProject.contains("APQA") && !toDLName.isEmpty())
    	toDLName = ",DL-JBDTA_Boeing_APQP@exchange.boeing.com";
    else if(strProject!=null && (strProject.contains("MBD") || strProject.contains("MBI")) && toDLName.isEmpty())
    	toDLName = "DL-JBDTA_Boeing_MBIMBD@exchange.boeing.com";
    else if(strProject!=null && (strProject.contains("MBD") || strProject.contains("MBI")) && !toDLName.isEmpty())
    	toDLName += ",DL-JBDTA_Boeing_MBIMBD@exchange.boeing.com";
    else if(strConsApp!=null && strConsApp.contains("MCS") && toDLName.isEmpty())
    	toDLName = "DL-JBDTA_MCS_2026x@exchange.boeing.com";
    else if(strConsApp!=null && strConsApp.contains("MCS") && !toDLName.isEmpty())
    	toDLName += ",DL-JBDTA_MCS_2026x@exchange.boeing.com";
    else if(strConsApp!=null && (strConsApp.contains("CONTROL") || strConsApp.contains("SCRIN") || strConsApp.contains("SSCRisk")) && toDLName.isEmpty())
    	toDLName = "DL-JBDTA_SC_CONTROL_TOWER_SYSTEM@exchange.boeing.com";
    else if(strConsApp!=null && (strConsApp.contains("CONTROL") || strConsApp.contains("SCRIN") || strConsApp.contains("SSCRisk")) && !toDLName.isEmpty())
    	toDLName += ",DL-JBDTA_SC_CONTROL_TOWER_SYSTEM@exchange.boeing.com";
    else if(strConsApp!=null && strConsApp.contains("DOOR") && toDLName.isEmpty())
    	toDLName = "DL-JBDTA_DOORS@exchange.boeing.com";
    else if(strConsApp!=null && strConsApp.contains("DOOR") && !toDLName.isEmpty())
    	toDLName += ",DL-JBDTA_DOORS@exchange.boeing.com";
    else if(strConsApp!=null && strConsApp.contains("FT") && toDLName.isEmpty())
    	toDLName = "DL-JBDTA_FT_only@exchange.boeing.com";
    else if(strConsApp!=null && strConsApp.contains("FT") && !toDLName.isEmpty())
    	toDLName += ",DL-JBDTA_FT_only@exchange.boeing.com";
    else if(strConsApp!=null && strConsApp.contains("3DX") && toDLName.isEmpty())
    	toDLName = "DL-JBDTA_3DX_2026x@exchange.boeing.com";
    else if(strConsApp!=null && strConsApp.contains("3DX") && !toDLName.isEmpty())
    	toDLName += ",DL-JBDTA_3DX_2026x@exchange.boeing.com";
    else if(toDLName.isEmpty())
    	toDLName = "DL-JBDTA_VCP_DDP_Imports@exchange.boeing.com";
    
    String arguments[] = new String[7];
	if(UIUtil.isNotNullAndNotEmpty(strOnwer)){
		arguments[0] = PropertyUtil.getEnvironmentProperty(context,MX_SMTP_HOST);
		arguments[1] = "DL-JBDTADDP@exchange.boeing.com"; //FROM users
		arguments[2] = toDLName; //TO user
		arguments[3] = DomainConstants.EMPTY_STRING; //fileAttachment
		arguments[4] = subject; // subject 
		arguments[5] = htmlBody.toString(); // message
		arguments[6] = "DL-JBDTA_VCP"; //system properties
		
		sendEMailToUser(arguments);
	}
}

private void notifyUserForSupplierDDPRejected(Map attributes,String strObjNmae,Context context, String strVCPAppName,String strUser) throws Exception {
	
	System.out.println("attributes::notifyUserForSupplierDDPRejected::"+attributes);
	
	String subject = "Supplier - "+(String)attributes.get("attribute[BOE_DDPSenderOrganization]")+ ", DDP package has been rejected on review.";
	String strProject = (String) attributes.get("attribute[BOE_DDPImportProject]");
	String strConsApp = (String) attributes.get("attribute[BOE_ConsumingApplication]");
	Date now = new Date();
    SimpleDateFormat sdf = new SimpleDateFormat("yyyy/MM/dd hh:mm:ss a", Locale.ENGLISH);
    String formatted = sdf.format(now);
    
    String strOnwer = context.getUser();
    StringList slOrgNum = FrameworkUtil.split((String)attributes.get("attribute[BOE_DDPSenderOrganizationNumber]"), PIPE); 
    // Build HTML body similar to screenshot
    
 // Build HTML body — DDP Reject Email Notification
    String htmlBody = "<html><body style=\"margin:0;padding:0;font-family:Arial,Helvetica,sans-serif;color:#222;background:#f4f4f4;\">"

        // ===== Outer container =====
        + "<table width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" style=\"background:#f4f4f4;\">"
        + "<tr><td align=\"center\" style=\"padding:20px 0;\">"
        + "<table width=\"800\" cellpadding=\"0\" cellspacing=\"0\" style=\"background:#ffffff;border:1px solid #ddd;border-radius:6px;overflow:hidden;\">"

        // ===== Dark teal header banner =====
        + "<tr>"
        + "<td style=\"background:#1a5276;padding:30px 40px 25px 40px;\">"
        +   "<span style=\"display:inline-block;background:#1a3c5e;color:#fff;font-size:12px;font-weight:700;"
        +     "padding:4px 12px;border-radius:3px;letter-spacing:1px;\">"
        +     "&#9670; 3DEXPERIENCE"
        +   "</span>"
        +   "<h1 style=\"color:#ffffff;font-size:28px;font-weight:700;margin:15px 0 5px 0;\">"
        +     "Supplier Collaboration DDP Reject Email Notification"
        +   "</h1>"
        +   "<p style=\"color:#a8c6d8;font-size:14px;margin:0;\">"
        +     "Automated Data Package Exchange Report"
        +   "</p>"
        + "</td>"
        + "</tr>"

        // ===== Red reject callout =====
        + "<tr>"
        + "<td style=\"padding:20px 40px 10px 40px;\">"
        +   "<table cellpadding=\"0\" cellspacing=\"0\" style=\"background:#f0f0f0;border-radius:4px;\">"
        +   "<tr>"
        +     "<td style=\"background:#dc3545;width:40px;text-align:center;vertical-align:middle;"
        +       "border-radius:4px 0 0 4px;\">"
        +       "<span style=\"color:#fff;font-size:20px;font-weight:bold;\">&#10007;</span>"
        +     "</td>"
        +     "<td style=\"padding:10px 16px;font-size:14px;font-weight:600;color:#333;\">"
        +       "Supplier - " + htmlEscape((String) attributes.get("attribute[BOE_DDPSenderOrganization]")) + ", DDP package has been rejected on review."
        +     "</td>"
        +   "</tr>"
        +   "</table>"
        + "</td>"
        + "</tr>"

        // ===== Main data table =====
        + "<tr>"
        + "<td style=\"padding:15px 40px 20px 40px;\">"
        +   "<table width=\"100%\" cellpadding=\"0\" cellspacing=\"0\""
        +     " style=\"border-collapse:collapse;font-size:14px;border:1px solid #ddd;\">"
        +     row("Operation Name", "Import Supplier DDP", null)
        +     row("DDP File Name", (String) attributes.get("attribute[BOE_DDPImportFileName]"), null)
        +     row("DDP Manifest File Name", (String) attributes.get("attribute[BOE_DDPManifestFileNames]"), null)
        +     row("DDP Source File Names", (String) attributes.get("attribute[BOE_DDPSourceFileNames]"), null);

    // Consuming Application — red if missing
    if (UIUtil.isNullOrEmpty((String) attributes.get("attribute[BOE_ConsumingApplication]"))) {
        htmlBody += row("DDP Consuming Application Names",
            "Consuming Application is not present on package manifest xml.", "red");
    } else {
        htmlBody += row("DDP Consuming Application Names",
            (String) attributes.get("attribute[BOE_ConsumingApplication]"), null);
    }

    htmlBody += row("Time of Request Created", formatted, null)
        + row("DDP Reject Request Name", strObjNmae, null)
        + row("Sender's Organization Name",
            (String) attributes.get("attribute[BOE_DDPSenderOrganization]") + " - " + (String) slOrgNum.get(0), null)
        + row("Sender's Organization Number", (String) slOrgNum.get(1), null)
        + row("Reviewer's Organization Name", "Boeing - The Boeing Company", null)
        + row("Reviewer's Organization Number", "81205", null)
        + row("Reviewed By", (String) PersonUtil.getFullName(context, strUser), null)
        + row("Resolution Recommendation", (String) attributes.get("attribute[Resolution Recommendation]"), null)
        + row("3DX Environment", "JBDTA - 3DX 2026x", null)

        +   "</table>"  // end main data table
        + "</td>"
        + "</tr>"

        // ===== Footer disclaimer =====
        + "<tr>"
        + "<td style=\"padding:10px 40px 25px 40px;\">"
        +   "<p style=\"margin:0 0 4px;font-size:12px;color:#e53935;font-weight:bold;font-style:italic;\">&#9888;"
        +     "Please do not reply to this email. This is 3DX PLM VCP App System generated email."
        +   "</p>"
        + "</td>"
        + "</tr>"

        + "</table>"  // end inner white container
        + "</td></tr>"
        + "</table>"  // end outer background table
        + "</body></html>";
    
    String toDLName = "ext-jbdta-datatransfernotification@ml.jaxa.jp";
    
    if(strProject!=null && strProject.contains("APQA") && toDLName.isEmpty())
    	toDLName = "DL-JBDTA_Boeing_APQP@exchange.boeing.com";
    else if(strProject!=null && strProject.contains("APQA") && !toDLName.isEmpty())
    	toDLName = ",DL-JBDTA_Boeing_APQP@exchange.boeing.com";
    else if(strProject!=null && (strProject.contains("MBD") || strProject.contains("MBI")) && toDLName.isEmpty())
    	toDLName = "DL-JBDTA_Boeing_MBIMBD@exchange.boeing.com";
    else if(strProject!=null && (strProject.contains("MBD") || strProject.contains("MBI")) && !toDLName.isEmpty())
    	toDLName += ",DL-JBDTA_Boeing_MBIMBD@exchange.boeing.com";
    else if(strConsApp!=null && strConsApp.contains("MCS") && toDLName.isEmpty())
    	toDLName = "DL-JBDTA_MCS_2026x@exchange.boeing.com";
    else if(strConsApp!=null && strConsApp.contains("MCS") && !toDLName.isEmpty())
    	toDLName += ",DL-JBDTA_MCS_2026x@exchange.boeing.com";
    else if(strConsApp!=null && (strConsApp.contains("CONTROL") || strConsApp.contains("SCRIN") || strConsApp.contains("SSCRisk")) && toDLName.isEmpty())
    	toDLName = "DL-JBDTA_SC_CONTROL_TOWER_SYSTEM@exchange.boeing.com";
    else if(strConsApp!=null && (strConsApp.contains("CONTROL") || strConsApp.contains("SCRIN") || strConsApp.contains("SSCRisk")) && !toDLName.isEmpty())
    	toDLName += ",DL-JBDTA_SC_CONTROL_TOWER_SYSTEM@exchange.boeing.com";
    else if(strConsApp!=null && strConsApp.contains("DOOR") && toDLName.isEmpty())
    	toDLName = "DL-JBDTA_DOORS@exchange.boeing.com";
    else if(strConsApp!=null && strConsApp.contains("DOOR") && !toDLName.isEmpty())
    	toDLName += ",DL-JBDTA_DOORS@exchange.boeing.com";
    else if(strConsApp!=null && strConsApp.contains("FT") && toDLName.isEmpty())
    	toDLName = "DL-JBDTA_FT_only@exchange.boeing.com";
    else if(strConsApp!=null && strConsApp.contains("FT") && !toDLName.isEmpty())
    	toDLName += ",DL-JBDTA_FT_only@exchange.boeing.com";
    else if(strConsApp!=null && strConsApp.contains("3DX") && toDLName.isEmpty())
    	toDLName = "DL-JBDTA_3DX_2026x@exchange.boeing.com";
    else if(strConsApp!=null && strConsApp.contains("3DX") && !toDLName.isEmpty())
    	toDLName += ",DL-JBDTA_3DX_2026x@exchange.boeing.com";
    else if(toDLName.isEmpty())
    	toDLName = "DL-JBDTA_VCP_DDP_Imports@exchange.boeing.com";
    
    String arguments[] = new String[7];
	if(UIUtil.isNotNullAndNotEmpty(strOnwer)){
		arguments[0] = PropertyUtil.getEnvironmentProperty(context,MX_SMTP_HOST);
		arguments[1] = "DL-JBDTADDP@exchange.boeing.com"; //FROM users
		arguments[2] = toDLName; //TO user
		arguments[3] = DomainConstants.EMPTY_STRING; //fileAttachment
		arguments[4] = subject; // subject 
		arguments[5] = htmlBody.toString(); // message
		arguments[6] = "DL-JBDTA_VCP"; //system properties
		
		sendEMailToUser(arguments);
	}
}


private String row(String stringKey, String stringValue, String color) {
	
	String html = "<tr>";
	
	if(UIUtil.isNotNullAndNotEmpty(color))
		html += "<td style=\"padding:6px 12px;border:1px solid #ddd;color:"+color+";font-weight:600;\">";
	else
		html += "<td style=\"padding:6px 12px;border:1px solid #ddd;background:#f7f7f7;font-weight:600;\">";
	
	html += htmlEscape(stringKey) + "</td>";
			
	if(UIUtil.isNotNullAndNotEmpty(color))		
		html += "<td style=\"padding:6px 12px;border:1px solid #ddd;color:"+color+";\">";
    else
    	html += "<td style=\"padding:6px 12px;border:1px solid #ddd;\">";
	
	html += htmlEscape(stringValue) + "</td>"
         + "</tr>";
	
	return html;
}

private String htmlEscape(String s) {
    if (s == null) return EMPTY;
    return s.replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&#39;");
}

/**
 * Create Object.
 * @param context
 * @param type,name,rev,vault,policy
 * @return String
 * @throws Exception
 */

public String getAutoName(Context context , String strPrefix,String strNumber, DomainObject dObj) throws Exception{
	String strAutoName = null;	
	int nextNumber = 0;
	try{					
		if(strNumber.length()==1 && Integer.parseInt(strNumber) < 10) {
			strAutoName = strPrefix + "000000" + strNumber;
			nextNumber = Integer.parseInt(strNumber) + 1;
		} else if(strNumber.length()==2 && Integer.parseInt(strNumber) < 100) {
			strAutoName = strPrefix + "00000" + strNumber;
			nextNumber = Integer.parseInt(strNumber) + 1;
		} else if(strNumber.length()==3 && Integer.parseInt(strNumber) < 1000) {
			strAutoName = strPrefix + "0000" + strNumber;
			nextNumber = Integer.parseInt(strNumber) + 1;
		} else if(strNumber.length()==4 && Integer.parseInt(strNumber) < 10000) {
			strAutoName = strPrefix + "000" + strNumber;
			nextNumber = Integer.parseInt(strNumber) + 1;
		} else if(strNumber.length()==5 && Integer.parseInt(strNumber) < 100000) {
			strAutoName = strPrefix + "00" + strNumber;
			nextNumber = Integer.parseInt(strNumber) + 1;
		} else if(strNumber.length()==6 && Integer.parseInt(strNumber) < 1000000) {
			strAutoName = strPrefix + "0" + strNumber;
			nextNumber = Integer.parseInt(strNumber) + 1;
		} else if(strNumber.length()>=7) {
			strAutoName = strPrefix + strNumber;
			nextNumber = Integer.parseInt(strNumber) + 1;
		}
		
		dObj.setAttributeValue(context, VPLM_COUNTER_ATTR_NAME, ""+nextNumber);
	}
	catch(Exception e){
		LOGGER.error(FAILED_TO_GET_AUTO_NAME + e.getMessage());
	} finally {
		ContextUtil.popContext(context);
	}
	return strAutoName;
}

/**
 * Create Object.
 * @param context
 * @param type,name,rev,vault,policy
 * @return String
 * @throws Exception
 */

public String createImportDDPObject(Context context , String strType,String strName,String strRev,String strVault,String strPolicy) throws Exception{
	String DOBusId = null;		
	try{
		BusinessObject DOBusObj = new BusinessObject(strType, strName, strRev , strVault);
		boolean isDOExists 		= DOBusObj.exists(context);
		if(!isDOExists) {
			DomainObject domObj = DomainObject.newInstance(context);
			domObj.createObject(context, strType, strName, strRev, strPolicy, strVault);
			DOBusId = domObj.getInfo(context, ID);
		}
	}
	catch(Exception e){
		LOGGER.error(FAILED_TO_CREATE_DATAOBJECT + e.getMessage());
	}
	return DOBusId;
}

public void sendEMailToUser(String[] paramArrayOfString) throws Exception
{
	try
	{
	  String strSMTPHost = paramArrayOfString[0];
	  String strEmailId = paramArrayOfString[1];
	  String strTaskOwner = paramArrayOfString[2];
	  String strEmptyString = paramArrayOfString[3];
	  String strSubject = paramArrayOfString[4];
	  String strMailMessage = paramArrayOfString[5];
	  String strFromUser = paramArrayOfString[6];
	  Properties localProperties = System.getProperties();
	  localProperties.put("mail.smtp.host", "relay.boeing.com");
	  localProperties.put("mail.smtp.port", "25");
	  localProperties.put("mail.smtp.auth", "false");
	  localProperties.put("mail.smtp.starttls.enable", "false"); 
	  Session localSession = Session.getInstance(localProperties, null);
	  MimeMessage localMimeMessage = new MimeMessage(localSession);
	  localMimeMessage.setFrom(new InternetAddress(strEmailId, strFromUser));
	  if ((strTaskOwner != null) && (strTaskOwner.indexOf(",") != -1)) {
		localMimeMessage.addRecipients(Message.RecipientType.TO, InternetAddress.parse(strTaskOwner));
	  } else {
		localMimeMessage.addRecipient(Message.RecipientType.TO, new InternetAddress(strTaskOwner));
	  }
	  localMimeMessage.setSubject(strSubject);
	  MimeBodyPart localMimeBodyPart = new MimeBodyPart();
	  localMimeBodyPart.setContent(strMailMessage,"text/html");
	  MimeMultipart localMimeMultipart = new MimeMultipart();
	  localMimeMultipart.addBodyPart(localMimeBodyPart);
	  if ((strEmptyString != null) && (!"".equals(strEmptyString)))
	  {
		localMimeBodyPart = new MimeBodyPart();
		FileDataSource localFileDataSource = new FileDataSource(strEmptyString);
		localMimeBodyPart.setDataHandler(new DataHandler(localFileDataSource));
		String strFileName = EMPTY;
		if (strEmptyString.indexOf(FORWARD_SLASH) != -1) {
		  strFileName = strEmptyString.substring(strEmptyString.lastIndexOf(FORWARD_SLASH) + 1, strEmptyString.length());
		}
		localMimeBodyPart.setFileName(strFileName);
		localMimeMultipart.addBodyPart(localMimeBodyPart);
	  }
	  localMimeMessage.setContent(localMimeMultipart);
	  Transport.send(localMimeMessage);
	  
	}
	catch (Exception e)
	{
	  e.printStackTrace();
	}
}

public String prepaireSSCBasedManifest(Context context , Map<String, String> paramMap, DomainObject OOTBDO)  throws Exception {
	
	String sReturn = EMPTY;
	String strFilePath = (String)paramMap.get(FILE_PATH);
	String strFileName = (String)paramMap.get(FILE_NAME);
	if(paramMap!=null && !paramMap.isEmpty()) {
		String strType = (String)paramMap.get(TYPE);
		System.out.println("strType : {} "+strType);
		
	}
	
	return sReturn;
	
}

public void prepaireMDZipBasedManifest(Context context , Map<String, String> paramMap, DomainObject OOTBDO, Map hmMapPUB, StringList slManifestTypes,StringList slDocFiles)  throws Exception {
	
	String strFilePath = (String)paramMap.get(FILE_PATH);
	String strFileName = (String)paramMap.get(FILE_NAME);
	if(paramMap!=null && !paramMap.isEmpty()) {
		String strType = (String)paramMap.get(KEY_MSOSA_MODEL_TYPE);
		System.out.println("strType : {} "+strType);
		
		prepareMDzipXMLFiles(context,strType,strFilePath, strFileName, OOTBDO, paramMap, hmMapPUB, slManifestTypes, slDocFiles);
		
	}
	
}

private Map convertDocumentDescriptionValueToMap(String strDescription, DomainObject OOTBDO) throws Exception {
	
	String input = null;
	Map<String, String> dataMap = new HashMap<>();
	if(UIUtil.isNotNullAndNotEmpty(strDescription) && (strDescription.contains("Cameo MDZip") || strDescription.contains("Model Data"))) {
		if(UIUtil.isNotNullAndNotEmpty(strDescription) && strDescription.contains("Cameo MDZip"))
		{
			input = strDescription.replace("Cameo MDZip ", "");
		} else if(UIUtil.isNotNullAndNotEmpty(strDescription) && strDescription.contains("Model Data")) {
			input = strDescription.replace("Model Data ", "");
		}	
		
	    String[] pipeParts = input.split("\\|");

	    // 3. Loop through each part and split by the first hyphen
	    for (String part : pipeParts) {
	        // split("-", 2) ensures it only splits on the first hyphen found
	        String[] keyValue = part.split("-", 2);
	        
	        if (keyValue.length == 2) {
	            String key = keyValue[0].trim();
	            String value = keyValue[1].trim();
	            
	            // 4. Put the pairs into the map
	            dataMap.put(key, value);
	        }
	    }
	}
	
    // Print the final Map to verify the output
    System.out.println("--- Extracted Map Data ---");
    dataMap.forEach((key, value) -> System.out.println(key + " : " + value));
    
	return dataMap;
}

public void prepareMDzipXMLFiles(Context context, String strType, String strFilePath, String strFileName, DomainObject OOTBDO, Map<String, String> paramMap, Map hmMapPUB,StringList slManifestTypes,StringList slDocFiles) throws Exception {
	String unZipFilePath = null;
	String modelTypeName = null;
	File mdzipFile = null;
	int slDocFilesSize = slDocFiles.size();
	StringList slDocFinalModelDataFiles = new StringList();
	String sFN = null;
	if(slDocFilesSize>0) {
		for(int i=0;i<slDocFilesSize;i++) {
			sFN = (String)slDocFiles.get(i);
			if(sFN!=null && !sFN.contains(MDZIP_EXTENSION))
				slDocFinalModelDataFiles.add(sFN);
		}
	}
	
	File folder = new File(strFilePath);

    // Filter out everything except files ending with .mdzip
    FilenameFilter filter = new FilenameFilter() {
        @Override
        public boolean accept(File dir, String name) {
            return name.toLowerCase().endsWith(MDZIP_EXTENSION);
        }
    };
    
    // Filter out everything except files ending with .mdzip
    FilenameFilter filterSSC = new FilenameFilter() {
        @Override
        public boolean accept(File dir, String name) {
            return   slDocFinalModelDataFiles.contains(name);
        }
    };

    File[] files = folder.listFiles(filter);
    File[] filesSSC = folder.listFiles(filterSSC);
    
    LinkedHashSet<String> set = new LinkedHashSet<>(slDocFinalModelDataFiles);
    
    slDocFinalModelDataFiles.clear();
    slDocFinalModelDataFiles.addAll(set);
    
    if (files != null && files.length>0) {
    	modelTypeName = TYPE_MDZIP;
    	BOE_UseCaseExtractor_0.read_MDZIP_Contents(unZipFilePath,strFilePath);
    	BOE_ExtractRequirements_1.read_MDZIP_Contents(unZipFilePath,strFilePath);
    	BOE_ExtractSystemRequirement_2.read_MDZIP_Contents(unZipFilePath,strFilePath);
    	BOE_ExtractFunction_3.read_MDZIP_Contents(unZipFilePath,strFilePath);
    	BOE_ExtractSystemComponent_4.read_MDZIP_Contents(unZipFilePath,strFilePath);
    	BOE_ExtractComponentInterface_5.read_MDZIP_Contents(unZipFilePath,strFilePath);
    	
    	
    	// Step 6: Generate DigitalDataPackage.xml
        Document ddpDoc = buildDdpDocumentForRequirement(mdzipFile,paramMap, OOTBDO, context,strFilePath,modelTypeName, hmMapPUB, slManifestTypes,slDocFinalModelDataFiles);

    	// Step 7: Write output
        
        File outputFile = new File(strFilePath+"/DigitalDataPackage_"+modelTypeName+XML_EXTENSION);
        writeXml(ddpDoc, outputFile);
        System.out.println("DigitalDataPackage_"+modelTypeName+".xml written to: " + outputFile.getAbsolutePath());
        BOE_MergeAllPackageManifest.read_ExtractedXML(strFilePath,modelTypeName);
        System.out.println("Main DigitalDataPackage_"+modelTypeName+".xml written to: " + outputFile.getAbsolutePath());
    } 
     
    if (filesSSC != null && filesSSC.length>0) {
    	modelTypeName = "ModelData";
    	// Step 6: Generate DigitalDataPackage.xml
        Document ddpDoc = buildDdpDocumentForRequirement(mdzipFile,paramMap, OOTBDO, context,strFilePath,modelTypeName,hmMapPUB, slManifestTypes,slDocFinalModelDataFiles);

        File outputFile = new File(strFilePath+"/DigitalDataPackage_"+modelTypeName+XML_EXTENSION);
        writeXml(ddpDoc, outputFile);
        System.out.println("DigitalDataPackage_"+modelTypeName+".xml written to: " + outputFile.getAbsolutePath());
    }
	
}

private Document buildDdpDocumentForRequirement(File mdzipFile, Map<String, String> paramMap, DomainObject OOTBDO, Context context, String strFilePath, String modelTypeName, Map hmMapPUB,StringList slManifestTypes, StringList slDocFinalModelDataFiles) throws Exception {
	DocumentBuilderFactory dbf = DocumentBuilderFactory.newInstance();
    dbf.setNamespaceAware(true);
    DocumentBuilder db = dbf.newDocumentBuilder();
    Document doc = db.newDocument();
    doc.setXmlStandalone(true);

    // Root: <DigitalDataPackage>
	Element root = doc.createElement("DigitalDataPackage");
	root.setAttribute("xmlns:xsi", "http://www.w3.org/2001/XMLSchema-instance");
	root.setAttribute("xmlns:dc", "http://purl.org/dc/elements/1.1/");
	root.setAttribute("xmlns:dcterms", "http://purl.org/dc/terms/");
	root.setAttribute("xmlns:tdp", "http://www.mossec.org/manifests/1.0");
	root.setAttribute("xmlns:geo", "http://www.prostep.org/ontologies/ddp/geometry/4.0");
	root.setAttribute("xmlns:dim", "http://www.prostep.org/ontologies/ddp/dimensions/4.0");
	root.setAttribute("xmlns:dic", "http://www.prostep.org/ontologies/ddp/dictionary/4.0");
	root.setAttribute("xmlns:xs", "http://www.w3.org/2001/XMLSchema");
	root.setAttribute("xmlns:dcmitype", "http://purl.org/dc/dcmitype/");
	root.setAttribute("xsi:noNamespaceSchemaLocation", "DigitalDataPackage.xsd");
	root.setAttribute("Version", "4.0");
	
	
	
    doc.appendChild(root);

    String projectName = (String)OOTBDO.getAttributeValue(context, KEY_TITLE);
    String timestamp = new SimpleDateFormat("yyyy-MM-dd'T'HHmmss'Z'").format(new Date());

    // --- Header ---
    Element header = buildHeader(doc, projectName, timestamp, paramMap, OOTBDO, context);
    root.appendChild(header);

    // --- Comments ---
    root.appendChild(doc.createElement("Comments"));

    // --- Views ---
    Element views = buildViews(doc, paramMap, OOTBDO, context, hmMapPUB);
    root.appendChild(views);

    // --- Dictionary ---
    Element dictionary = buildDictionary(doc, mdzipFile, paramMap, OOTBDO, context, strFilePath, db, modelTypeName, hmMapPUB, slManifestTypes,slDocFinalModelDataFiles);
    root.appendChild(dictionary);

    return doc;
}


/**
 * Parses the com.nomagic.magicdraw.uml_model.model XML and extracts all
 * uml:Model, uml:Package, and uml:Class elements with their hierarchy.
 */
public List<UmlElement> parseUmlElements(String xml) throws Exception {
    DocumentBuilderFactory dbf = DocumentBuilderFactory.newInstance();
    dbf.setNamespaceAware(true);
    Document doc = dbf.newDocumentBuilder().parse(new ByteArrayInputStream(xml.getBytes("UTF-8")));

    List<UmlElement> elements = new ArrayList<>();

    // Find the root <uml:Model> element
    NodeList modelNodes = doc.getElementsByTagNameNS("http://www.omg.org/spec/UML/20131001", "Model");
    if (modelNodes.getLength() == 0) {
        // Fallback: try without namespace
        modelNodes = doc.getElementsByTagName("uml:Model");
    }

    for (int i = 0; i < modelNodes.getLength(); i++) {
        Element modelEl = (Element) modelNodes.item(i);
        collectElement(modelEl, null, elements);
    }
    return elements;
}
	
/**
 * Recursively collects UML elements (Model, Package, Class) from the DOM tree.
 */
public void collectElement(Element el, String parentId, List<UmlElement> elements) throws Exception {
    String xmiType = el.getAttribute("xmi:type");
    if (xmiType.isEmpty()) {
        // Derive from tag name (e.g. uml:Model)
        xmiType = el.getTagName();
    }

    // Only collect Model, Package, Class types
    if (!isRelevantType(xmiType)) return;

    UmlElement uml = new UmlElement();
    uml.xmiId = el.getAttribute("xmi:id");
    uml.name = el.getAttribute(NAME);
    uml.xmiType = xmiType;
    uml.parentId = parentId;

    if (uml.xmiId != null && !uml.xmiId.isEmpty()) {
        // Check for duplicate: skip if an element with the same xmiId already exists
        boolean isDuplicate = false;
        for (UmlElement existing : elements) {
            if (uml.xmiId.equals(existing.xmiId)) {
                isDuplicate = true;
                break;
            }
        }
        if (!isDuplicate) {
            elements.add(uml);
        }
    }

    // Recurse into packagedElement children
    NodeList children = el.getChildNodes();
    for (int i = 0; i < children.getLength(); i++) {
        Node child = children.item(i);
        if (child.getNodeType() == Node.ELEMENT_NODE) {
            Element childEl = (Element) child;
            if ("packagedElement".equals(childEl.getLocalName()) ||
                "packagedElement".equals(childEl.getTagName())) {
                collectElement(childEl, uml.xmiId, elements);
            }
        }
    }
}

public boolean isRelevantType(String xmiType) throws Exception {
    return xmiType != null && (
        xmiType.contains("Model") ||
        xmiType.contains("Package") ||
        xmiType.contains("Class")
    );
}



// --- Header ---

private Element buildHeader(Document doc, String projectName, String timestamp, Map<String, String> paramMap, DomainObject OOTBDO, Context context) throws Exception{
    Element header = doc.createElement(HEADER);

    // SecurityClassification
    Element secClass = doc.createElement(SECURITY_CLASSIFICATION);
    appendDcElement(doc, secClass, DC_DESCRIPTION, STR_EXPORT_CONTROL);
    secClass.appendChild(doc.createElement(DCTERMS_ACCESS_RIGHTS));
    header.appendChild(secClass);

    // Copyright
    Element copyright = doc.createElement(STR_COPYRIGHT);
    Element owners = doc.createElement(OWNERS);
    Element owner = doc.createElement(STR_OWNER);
    owner.setAttribute(KEY_REF, ORG_BOEING);
    owners.appendChild(owner);
    copyright.appendChild(owners);
    copyright.appendChild(doc.createElement(DCTERMS_RIGHTS));
    header.appendChild(copyright);

    // Envelope
    String strUserName = (String) OOTBDO.getInfo(context, OWNER);
    
    Element envelope = doc.createElement(ENVELOPE);
    appendDcElement(doc, envelope, DC_IDENTIFIER,BOEING_81205_PREFIX + projectName + STR_UNDERSCORE + timestamp);
    appendDcElement(doc, envelope, DC_TITLE, projectName);
    appendDcElement(doc, envelope, DC_DESCRIPTION, DDP_GENERATED_FROM + projectName + EMPTY);
    appendDcElement(doc, envelope, DCTERMS_CREATED,
            new SimpleDateFormat(M_D_YYYY_H_MM_SS_A).format(new Date()));
    envelope.appendChild(doc.createElement(ACKNOWLEDGE));
    Element sender = doc.createElement(SENDER);
	sender.setAttribute(KEY_REF, ORG_BOEING);
    envelope.appendChild(sender);
    Element recipient = doc.createElement(RECIPIENT);
    recipient.setAttribute(KEY_REF, ORG_PREFIX+(String)paramMap.get(RECEIVING_ORG));
    envelope.appendChild(recipient);
    header.appendChild(envelope);

    // Message   (String)slDesc.elementAt(3)
    
    Element message = doc.createElement(MESSAGE);
    Element definedBy = doc.createElement(DEFINED_BY);
	definedBy.setAttribute(KEY_REF, PERSON_DOT+(String)PersonUtil.getFullName(context, strUserName));
    message.appendChild(definedBy);
    Element approval = doc.createElement(APPROVAL);
    Element approvedBy = doc.createElement(APPROVED_BY);
    approvedBy.setAttribute(KEY_REF, ORG_BOEING);
    approval.appendChild(approvedBy);
    approval.appendChild(doc.createElement(DCTERMS_DATE_ACCEPTED));
    message.appendChild(approval);
    
    Element Process = doc.createElement(PROCESS);
    Process.setAttribute(KEY_REF, EMPTY);
    message.appendChild(Process);
    
    Element Project = doc.createElement(STR_PROJECT);
    Project.setAttribute(KEY_REF, EMPTY);
    message.appendChild(Project);
    
    Element Product = doc.createElement(PRODUCT);
    Product.setAttribute(KEY_REF, EMPTY);
    message.appendChild(Product);
    
    header.appendChild(message);

    // Conversation
    Element conversation = doc.createElement(CONVERSATION);
    conversation.appendChild(doc.createElement(DC_IDENTIFIER));
    conversation.appendChild(doc.createElement(DC_TITLE));
    conversation.appendChild(doc.createElement(DC_DESCRIPTION));
    header.appendChild(conversation);

    return header;
}

// --- Views ---

private Element buildViews(Document doc, Map<String, String> paramMap, DomainObject OOTBDO, Context context, Map hmMapPUB) throws Exception {
String strUserName = (String) OOTBDO.getInfo(context, OWNER);

Element views = doc.createElement(VIEWS);

// Person view — build the tree
Element scViewP = doc.createElement(VIEW);
appendDcElement(doc, scViewP, DC_TITLE, PERSON);
Element scNodesP = doc.createElement(NODES);

Element rootNodeB = doc.createElement(NODE);
rootNodeB.setAttribute(KEY_REF, PERSON_DOT+(String)PersonUtil.getFullName(context, strUserName));
scNodesP.appendChild(rootNodeB);
Element rootNodeS = doc.createElement(NODE);
rootNodeS.setAttribute(KEY_REF, PERSON_DOT+(String)hmMapPUB.get(SELECT_BOE_TDP_RECEIVERS_FULL_NAME));
scNodesP.appendChild(rootNodeS);
scViewP.appendChild(scNodesP);
views.appendChild(scViewP);

return views;
}

/** Recursively builds <Node keyRef="..."> tree for the View section. */
private Element buildViewNodeTree(Document doc, UmlElement el,
                                          Map<String, List<UmlElement>> childrenMap) throws Exception {
    Element node = doc.createElement(NODE);
    node.setAttribute(KEY_REF, makeKey(SYSTEM_COMPONENT, el.name));

    List<UmlElement> children = childrenMap.get(el.xmiId);
    if (children != null) {
        for (UmlElement child : children) {
            node.appendChild(buildViewNodeTree(doc, child, childrenMap));
        }
    }
    return node;
}

public Map<String,String> getORGNameAndNumber() throws Exception {
	Map<String,String> hmOrgNameNumber = new HashMap<String,String>();
	hmOrgNameNumber.put(BOEING, THE_BOEING_COMPANY_81205);
	hmOrgNameNumber.put(JAXA, JAPAN_SPACE_AGENCY_SZ176);
	hmOrgNameNumber.put(KHI, KAWASAKI_HEAVY_INDUSTRIES_J1633);
	hmOrgNameNumber.put(MHI, MITSUBISHI_HEAVY_INDUSTRIES_SY740);
	hmOrgNameNumber.put(SBR, SUBARU_J3959);
	
	return hmOrgNameNumber;
}

// --Organization ---

public void appendOrganizationUnit(Document doc, Element modelPart) throws Exception {

	try {
		
		Map<String,String> hmOrgNameNumber = getORGNameAndNumber();
		
		String sKey = null,svalue=null;
		StringList slOrgNameNumber = null;
		for (Map.Entry<String, String> entry : hmOrgNameNumber.entrySet()) {
			sKey = entry.getKey();
			svalue = entry.getValue();
            
            slOrgNameNumber = FrameworkUtil.split(svalue, PIPE);
            
            Element elemTemp1 = doc.createElement(ORGANIZATION_UNIT);
            elemTemp1.setAttribute(KEY, ORG_PREFIX+sKey);
            Element elemTemp2 = doc.createElement(DC_IDENTIFIER);
            elemTemp1.appendChild(elemTemp2);
            
            Element elemTemp3 = doc.createElement(NUMBER);
            if(slOrgNameNumber!=null && !slOrgNameNumber.isEmpty())
            	elemTemp3.setTextContent(slOrgNameNumber.get(1));
            else
            	elemTemp3.setTextContent(EMPTY);
            
            elemTemp1.appendChild(elemTemp3);
            Element elemTemp4 = doc.createElement(DC_TITLE);
            if(slOrgNameNumber!=null && !slOrgNameNumber.isEmpty())
            	elemTemp4.setTextContent(slOrgNameNumber.get(0));
            else	
            	elemTemp4.setTextContent(EMPTY);
            
            elemTemp1.appendChild(elemTemp4);
            
            Element elemTemp5 = doc.createElement(MAIL);
            elemTemp1.appendChild(elemTemp5);
            
            Element elemTemp6 = doc.createElement(STREET);
            elemTemp1.appendChild(elemTemp6);
            
            Element elemTemp7 = doc.createElement(ZIP_CODE);
            elemTemp1.appendChild(elemTemp7);
            
            Element elemTemp8 = doc.createElement(CITY);
            elemTemp1.appendChild(elemTemp8);
            
            Element elemTemp9 = doc.createElement(COUNTRY);
            elemTemp1.appendChild(elemTemp9);
            
            modelPart.appendChild(elemTemp1);
            
        }
		
	} catch(Exception e) {
		e.printStackTrace();
	}
}


private Element buildDictionary(Document doc, File mdzipFile, Map<String, String> paramMap, DomainObject OOTBDO,Context context, String strFilePath, DocumentBuilder db, String modelTypeName, Map hmMapPUB,StringList slManifestTypes,StringList slDocFinalModelDataFiles) throws Exception {

String strUserName = (String) OOTBDO.getInfo(context, OWNER);
Element dictionary = doc.createElement(DICTIONARY);

// DictionaryEntities
Element entities = doc.createElement(DICTIONARY_ENTITIES);

//Add Persons
Element elemTempPerson = doc.createElement(PERSON);
elemTempPerson.setAttribute(KEY, PERSON_DOT+(String)PersonUtil.getFullName(context, strUserName));
Element elemTempPerson1 = doc.createElement(DC_IDENTIFIER);
elemTempPerson1.setTextContent(EMPTY);
elemTempPerson.appendChild(elemTempPerson1);
Element elemTempPerson2 = doc.createElement(NUMBER);
elemTempPerson2.setTextContent(EMPTY);
elemTempPerson.appendChild(elemTempPerson2);
Element elemTempPerson3 = doc.createElement(FIRSTNAME);
elemTempPerson.appendChild(elemTempPerson3);

Element elemTempPerson4 = doc.createElement(LASTNAME);
elemTempPerson.appendChild(elemTempPerson4);

Element elemTempPerson5 = doc.createElement(MAIL);
elemTempPerson5.setTextContent((String)PersonUtil.getEmail(context, strUserName));
elemTempPerson.appendChild(elemTempPerson5);

Element elemTempPerson6 = doc.createElement(STREET);
elemTempPerson.appendChild(elemTempPerson6);

Element elemTempPerson7 = doc.createElement(ZIP_CODE);
elemTempPerson.appendChild(elemTempPerson7);

Element elemTempPerson8 = doc.createElement(CITY);
elemTempPerson.appendChild(elemTempPerson8);

Element elemTempPerson9 = doc.createElement(COUNTRY);
elemTempPerson.appendChild(elemTempPerson9);

entities.appendChild(elemTempPerson);

appendSupPerson(entities,doc,paramMap, hmMapPUB);

dictionary.appendChild(entities);

appendOrganizationUnit(doc,entities);

// DictionaryRelations
Element relations = doc.createElement(DICTIONARY_RELATIONS);

dictionary.appendChild(relations);

// Sources — the mdzip file and its internal entries
Element sources = doc.createElement(SOURCES);


if(UIUtil.isNotNullAndNotEmpty(modelTypeName) && modelTypeName.equals(TYPE_MDZIP))
	buildMdzipReqSource(doc, mdzipFile, OOTBDO,context, strFilePath, sources, db);
else
	buildSSCReqSource(doc, mdzipFile, OOTBDO,context, strFilePath, sources, db,paramMap, slManifestTypes,slDocFinalModelDataFiles);


dictionary.appendChild(sources);

return dictionary;
}

private void buildSSCReqSource(Document doc, File mdzipFile, DomainObject OOTBDO, Context context, String strFilePath,
		Element sources, DocumentBuilder db, Map<String, String> paramMap,StringList slManifestTypes,StringList slDocFinalModelDataFiles) throws Exception {
	DomainObject object = null;
	int slDocFinalModelDataFilesSize = slDocFinalModelDataFiles.size();
	String sFileName = null;
	StringList slFname = null;
	String sFFormat = null;
	double sizeMb = 0.0;
	File file = null;
	
	File folder = new File(strFilePath);
    FilenameFilter filterXML = new FilenameFilter() {
        @Override
        public boolean accept(File dir, String name) {
            return name.toLowerCase().endsWith(XML_EXTENSION);
        }
    };
    
    File[] filesXML = folder.listFiles(filterXML);
	
	
	if(slDocFinalModelDataFilesSize>0) {
		for(int i=0;i<slDocFinalModelDataFilesSize;i++) {
			sFileName = (String)slDocFinalModelDataFiles.get(i);
			slFname = FrameworkUtil.split(sFileName, DOT);
			sFFormat = (String)slFname.elementAt(1).toUpperCase();
			file = new File(strFilePath+File.separator+sFileName);
			
			sizeMb = file.length() / (1024.0 * 1024.0);
			
			Element source = doc.createElement(STR_SOURCE);
		    appendDcElement(doc, source, DC_IDENTIFIER, file.getAbsolutePath());
		    appendDcElement(doc, source, DC_TITLE, file.getName());
		    appendDcElement(doc, source, DCTERMS_EXTENT, String.format(FLOAT_FORMAT_3_DECIMALS, sizeMb));
		    appendDcElement(doc, source, DC_FORMAT, sFFormat);
		    appendDcElement(doc, source, DCTERMS_CREATED,
		            new SimpleDateFormat(M_D_YYYY_H_MM_SS_A).format(new Date(file.lastModified())));
		    appendDcElement(doc, source, DCTERMS_MODIFIED,
		            new SimpleDateFormat(M_D_YYYY_H_MM_SS_A).format(new Date(file.lastModified())));
		    
		    Element elemTempOwner = doc.createElement(STR_OWNER);
			elemTempOwner.setAttribute(KEY_REF, ORG_BOEING);
			source.appendChild(elemTempOwner);
			
		    appendMDZIPModelManifestWithName(filesXML,doc,source,OOTBDO, context,sFileName);
		    
		    // ChildSources — one <Source> per ZIP entry
		    Element childSources = doc.createElement(CHILD_SOURCES);
		    source.appendChild(childSources);
		    sources.appendChild(source);
			
		}
	}
		
}

private void buildMdzipReqSource(Document doc, File mdzipFile, DomainObject OOTBDO, Context context, String strFilePath, Element sources, DocumentBuilder db) throws Exception {
	
    File folder = new File(strFilePath);

    // Filter out everything except files ending with .mdzip
    FilenameFilter filter = new FilenameFilter() {
        @Override
        public boolean accept(File dir, String name) {
            return name.toLowerCase().endsWith(MDZIP_EXTENSION);
        }
    };
    
 // Filter out everything except files ending with .mdzip
    FilenameFilter filterXML = new FilenameFilter() {
        @Override
        public boolean accept(File dir, String name) {
            return name.toLowerCase().endsWith(XML_EXTENSION);
        }
    };

    File[] files = folder.listFiles(filter);
    File[] filesXML = folder.listFiles(filterXML);
    
    double sizeMb = 0.0;
    if (files != null) {
        for (File file : files) {
            if (file.isFile()) { // Ensure it's not a directory named "something.mdzip"
                System.out.println(file.getAbsolutePath());
                
                
                sizeMb = file.length() / (1024.0 * 1024.0);

                Element source = doc.createElement(STR_SOURCE);
                appendDcElement(doc, source, DC_IDENTIFIER, file.getAbsolutePath());
                appendDcElement(doc, source, DC_TITLE, file.getName());
                appendDcElement(doc, source, DCTERMS_EXTENT, String.format(FLOAT_FORMAT_3_DECIMALS, sizeMb));
                appendDcElement(doc, source, DC_FORMAT, CAPITAL_ZIP);
                appendDcElement(doc, source, DCTERMS_CREATED,
                        new SimpleDateFormat(M_D_YYYY_H_MM_SS_A).format(new Date(file.lastModified())));
                appendDcElement(doc, source, DCTERMS_MODIFIED,
                        new SimpleDateFormat(M_D_YYYY_H_MM_SS_A).format(new Date(file.lastModified())));
                
                Element elemTempOwner = doc.createElement(STR_OWNER);
				elemTempOwner.setAttribute(KEY_REF, ORG_BOEING);
				source.appendChild(elemTempOwner);
				
                appendMDZIPModelManifestWithName(filesXML,doc,source,OOTBDO, context,file.getName());
                
                // ChildSources — one <Source> per ZIP entry
                Element childSources = doc.createElement(CHILD_SOURCES);
                source.appendChild(childSources);
                BOE_MdzipSourcesXmlGenerator_6.read_MDZIP_Contents(strFilePath, doc, childSources, db, file.getName());
                
                sources.appendChild(source);
                   
            }
        }
    } else {
        System.out.println(THE_PROVIDED_PATH_IS_INVALID_OR_IS_NOT_A_DIRECTORY);
    }
	
}

private void appendMDZIPModelManifestWithName(File[] filesXML, Document doc, Element source, DomainObject OOTBDO,
		Context context, String strFName) throws Exception {
	
	StringList slFname = FrameworkUtil.split(strFName, DOT);
	String sFWithoutFormat = (String)slFname.elementAt(0);
	String xmlFName = null;
	
	if (filesXML != null) {
        for (File file : filesXML) {
            if (file.isFile()) { // Ensure it's not a directory named "something.mdzip"
                System.out.println(file.getAbsolutePath());
                xmlFName = file.getName();
                
                if(xmlFName.contains(ARCHITECTURE_MANIFEST) && xmlFName.contains(sFWithoutFormat) && xmlFName.contains(XML_EXTENSION) && file.exists() && !file.isDirectory()) {
                	
					Path filePath = Paths.get(file.getAbsolutePath()); 
					String fileContent = Files.readString(filePath);
					fileContent = fileContent.trim();
					fileContent = fileContent.replace(XML_HEADER, EMPTY);
					fileContent = fileContent.replace(ARCHITECTURAL_MODEL_MANIFEST_OPEN_TAG, TDP_ARCHITECTURAL_MODEL_MANIFEST_OPEN_TAG);
					fileContent = fileContent.trim();
					DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
			        DocumentBuilder builder = factory.newDocumentBuilder();
			        
			        Document newDoc = builder.parse(new InputSource(new StringReader(fileContent)));
			        
			        Node importedNode = doc.importNode(newDoc.getDocumentElement(), true);
			        
			        source.appendChild(importedNode);
                	
                }
                else if(xmlFName.contains(REQUIREMENTS_MANIFEST) && xmlFName.contains(sFWithoutFormat) && xmlFName.contains(XML_EXTENSION) && file.exists() && !file.isDirectory()) {
                	Path filePath = Paths.get(file.getAbsolutePath()); 
					
					String fileContent = Files.readString(filePath);
					fileContent = fileContent.trim();
					fileContent = fileContent.replace(XML_HEADER, EMPTY);
					fileContent = fileContent.replace(REQUIREMENT_MODEL_MANIFEST_OPEN_TAG, TDP_REQUIREMENT_MODEL_MANIFEST_OPEN_TAG);
					fileContent = fileContent.trim();
					DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
			        DocumentBuilder builder = factory.newDocumentBuilder();
			        
			        Document newDoc = builder.parse(new InputSource(new StringReader(fileContent)));
			        
			        Node importedNode = doc.importNode(newDoc.getDocumentElement(), true);
			        
			        source.appendChild(importedNode);
                }
                else if(xmlFName.contains(BEHAVIORAL_MANIFEST) && xmlFName.contains(sFWithoutFormat) && xmlFName.contains(XML_EXTENSION) && file.exists() && !file.isDirectory()) {
                	Path filePath = Paths.get(file.getAbsolutePath()); 
					
					String fileContent = Files.readString(filePath);
					fileContent = fileContent.trim();
					fileContent = fileContent.replace(XML_HEADER, EMPTY);
					fileContent = fileContent.replace(TDP_BEHAVIORAL_MANIFEST_OPEN_TAG, TDP_BEHAVIORAL_MANIFEST_SIMPLE_OPEN_TAG);
					fileContent = fileContent.trim();
					DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
			        DocumentBuilder builder = factory.newDocumentBuilder();
			        
			        Document newDoc = builder.parse(new InputSource(new StringReader(fileContent)));
			        
			        Node importedNode = doc.importNode(newDoc.getDocumentElement(), true);
			        
			        source.appendChild(importedNode);
                }
                	
            }
        }
    } else {
        System.out.println(THE_PROVIDED_PATH_IS_INVALID_OR_IS_NOT_A_DIRECTORY);
    }
	
}

private void appendSupPerson(Element entities, Document doc, Map<String, String> paramMap, Map hmMapPUB) throws Exception {
	Element elemTempPerson = doc.createElement(PERSON);
	elemTempPerson.setAttribute(KEY, PERSON_DOT+(String)hmMapPUB.get(SELECT_BOE_TDP_RECEIVERS_FULL_NAME));
	Element elemTempPerson1 = doc.createElement(DC_IDENTIFIER);
	elemTempPerson1.setTextContent(EMPTY);
	elemTempPerson.appendChild(elemTempPerson1);
	Element elemTempPerson2 = doc.createElement(NUMBER);
	elemTempPerson2.setTextContent(EMPTY);
	elemTempPerson.appendChild(elemTempPerson2);
	Element elemTempPerson3 = doc.createElement(FIRSTNAME);
	elemTempPerson.appendChild(elemTempPerson3);
	
	Element elemTempPerson4 = doc.createElement(LASTNAME);
	elemTempPerson.appendChild(elemTempPerson4);
	
	Element elemTempPerson5 = doc.createElement(MAIL);
	elemTempPerson5.setTextContent(EMPTY);
	elemTempPerson.appendChild(elemTempPerson5);
	
	Element elemTempPerson6 = doc.createElement(STREET);
	elemTempPerson.appendChild(elemTempPerson6);
	
	Element elemTempPerson7 = doc.createElement(ZIP_CODE);
	elemTempPerson.appendChild(elemTempPerson7);
	
	Element elemTempPerson8 = doc.createElement(CITY);
	elemTempPerson.appendChild(elemTempPerson8);
	
	Element elemTempPerson9 = doc.createElement(COUNTRY);
	elemTempPerson.appendChild(elemTempPerson9);
	
	entities.appendChild(elemTempPerson);
}

/** Builds a <SystemComponent> entity element for the DictionaryEntities section. */
private Element buildSystemComponentEntity(Document doc, UmlElement el) throws Exception {
    Element sc = doc.createElement(SYSTEM_COMPONENT);
    sc.setAttribute(KEY, makeKey(SYSTEM_COMPONENT, el.name));

    appendDcElement(doc, sc, DC_IDENTIFIER, el.xmiId);
    sc.appendChild(doc.createElement(NUMBER));
    appendDcElement(doc, sc, DC_TITLE, el.name);
    appendDcElement(doc, sc, TYPE, el.xmiType);
    
    String timestamp = new SimpleDateFormat(YYYY_MM_DD_T_HH_MM_SS_Z).format(new Date());
    Element dateTime = doc.createElement(DATE_TIME);
    dateTime.setTextContent(timestamp);
    sc.appendChild(dateTime);
    sc.appendChild(doc.createElement(REVISION));
    return sc;
}



// ========================================================================
// Helpers
// ========================================================================



private void appendModelVerificationAndValidation(Document doc, Map hmMap, Element tdpBehavioralManifest) throws Exception {
	
	try {
        Element elemTemp = doc.createElement(MODEL_VERIFICATION_AND_VALIDATION);
		
		Element elemTemp2 = doc.createElement(MODEL_VERIFICATION);
		elemTemp.appendChild(elemTemp2);
		
		Element elemTemp3 = doc.createElement(VERIFICATION_SCENARIO);
		Element elemTemp4 = doc.createElement(UNIQUE_ID);
		elemTemp4.setTextContent(VERIFICATION_ID);
		elemTemp3.appendChild(elemTemp4);
		Element elemTemp5 = doc.createElement(LINKED_DOCUMENT);
		elemTemp5.setTextContent(STR_STRING);
		elemTemp3.appendChild(elemTemp5);
		elemTemp2.appendChild(elemTemp3);
		
		
		Element elemTemp6 = doc.createElement(MODEL_VALIDATION);
		elemTemp.appendChild(elemTemp6);
		
		Element elemTemp7 = doc.createElement(VALIDATION_SCENARIO);
		
		Element elemTemp8 = doc.createElement(UNIQUE_ID);
		elemTemp8.setTextContent(VERIFICATION_ID);
		elemTemp7.appendChild(elemTemp8);
		Element elemTemp9 = doc.createElement(LINKED_DOCUMENT);
		elemTemp9.setTextContent(STR_STRING);
		elemTemp7.appendChild(elemTemp9);
		elemTemp6.appendChild(elemTemp7);
		
        
		tdpBehavioralManifest.appendChild(elemTemp);
		
	} catch(Exception e) {
		e.printStackTrace();
	}
}


private void appendRequirementsVerificationAndValidationQualityInfo(Document doc, Map hmMap,
		Element tdpRequirementModelManifest) throws Exception {
	try {
        Element elemTemp = doc.createElement(REQUIREMENTS_VERIFICATION_AND_VALIDATION_QUALITY_INFO);
		
		Element elemTemp2 = doc.createElement(SPECIFICATION_COMPLETENESS);
		Element elemTemp3 = doc.createElement(SPECIFICATION_CONSISTENCY);
		Element elemTemp4 = doc.createElement(SPECIFICATION_VALIDATION);
		Element elemTemp5 = doc.createElement(QUALITY_VALIDATION_ASSOCIATED_DOCUMENT);
		
		elemTemp2.setTextContent(STR_TRUE);
		elemTemp3.setTextContent(STR_TRUE);
		elemTemp4.setTextContent(STR_TRUE);
		elemTemp5.setTextContent(DOCUMENT_QV_D32015);
		
		elemTemp.appendChild(elemTemp2);
		elemTemp.appendChild(elemTemp3);
		elemTemp.appendChild(elemTemp4);
		elemTemp.appendChild(elemTemp5);
        
        
        tdpRequirementModelManifest.appendChild(elemTemp);
		
	} catch(Exception e) {
		e.printStackTrace();
	}
	
}


private void appendModelVerificationAndValidationQualityInfo(Document doc, Map hmMap, Element tdpArchitecturalModelManifest) throws Exception {
	try {
        Element elemTemp = doc.createElement(MODEL_VERIFICATION_AND_VALIDATION_QUALITY_INFO);
		
		Element elemTemp2 = doc.createElement(QUALITY_VERIFICATION_SCENARIO);
		Element elemTemp3 = doc.createElement(QUALITY_VERIFIER);
		Element elemTemp4 = doc.createElement(QUALITY_VERIFICATION_SCENARIO_ASSOCIATED_DOCUMENT);
		Element elemTemp5 = doc.createElement(QUALITY_VALIDATION_SCENARIO);
		Element elemTemp6 = doc.createElement(QUALITY_VALIDATION_SCENARIO_ASSOCIATED_DOCUMENT);
		
		elemTemp2.setTextContent(EMPTY_STRING);
		elemTemp3.setTextContent(EMPTY_STRING);
		elemTemp4.setTextContent(EMPTY_STRING);
		elemTemp5.setTextContent(EMPTY_STRING);
		elemTemp6.setTextContent(EMPTY_STRING);
		
		elemTemp.appendChild(elemTemp2);
		elemTemp.appendChild(elemTemp3);
		elemTemp.appendChild(elemTemp4);
		elemTemp.appendChild(elemTemp5);
		elemTemp.appendChild(elemTemp6);
        
        tdpArchitecturalModelManifest.appendChild(elemTemp);
		
	} catch(Exception e) {
		e.printStackTrace();
	}
	
}

/** Creates a DDP key like "SystemComponent.OEM-Logical-Architecture" */
public String makeKey(String prefix, String name) throws Exception {
    return prefix + DOT + name.replace(SPACE, HYPHEN);
}

/** Finds the name of an element by xmiId. */
public String findName(List<UmlElement> elements, String xmiId) throws Exception {
    for (UmlElement el : elements) {
        if (el.xmiId.equals(xmiId)) return el.name;
    }
    return null;
}

/** Classifies a ZIP entry name into a format string for the DDP. */
public String classifyFormat(String entryName) throws Exception {
    if (entryName.endsWith(ENDS_WITH_DOT_PROPERTIES)) return STR_STRING;
    if (entryName.startsWith(STARTS_WITH_BINARY_HYPEN)) return XML;
    if (entryName.startsWith(STARTS_WITH_PROJECT_HYPEN)) return STR_STRING;
    // Most other entries are XML
    return XML;
}

/** Appends a child element with text content. */
public void appendDcElement(Document doc, Element parent, String tagName, String text) throws Exception{
    Element el = doc.createElement(tagName);
    if (text != null && !text.isEmpty()) {
        el.setTextContent(text);
    }
    parent.appendChild(el);
}

/** Writes a DOM Document to a file with indentation. */
public void writeXml(Document doc, File file) throws Exception {
    TransformerFactory tf = TransformerFactory.newInstance();
    Transformer transformer = tf.newTransformer();
    transformer.setOutputProperty(OutputKeys.INDENT, STR_YES);
    transformer.setOutputProperty(OutputKeys.ENCODING, UFT_8);
    transformer.setOutputProperty(OutputKeys.STANDALONE, STR_YES);
    transformer.setOutputProperty(XSLT_INDENT_AMOUNT, STR_FOUR);
    try (FileOutputStream fos = new FileOutputStream(file)) {
        transformer.transform(new DOMSource(doc), new StreamResult(fos));
    }
}

}
