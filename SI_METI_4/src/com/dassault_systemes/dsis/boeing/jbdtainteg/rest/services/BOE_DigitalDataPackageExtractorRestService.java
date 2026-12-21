
package com.dassault_systemes.dsis.boeing.jbdtainteg.rest.services;


import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.StringReader;

import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Collections;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.ws.rs.DefaultValue;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import jakarta.json.Json;
import jakarta.json.JsonObject;
import jakarta.json.JsonReader;
import jakarta.json.JsonValue;

import com.dassault_systemes.dsis.boeing.jbdtainteg.commonframework.Component;
import com.dassault_systemes.dsis.boeing.jbdtainteg.commonframework.ComponentFactory;
import com.dassault_systemes.dsis.boeing.jbdtainteg.services.BOE_DigitalDataPackageExtractorService;
import static com.dassault_systemes.dsis.boeing.jbdtainteg.utilities.BOE_Constants.*;
import com.dassault_systemes.platform.restServices.RestService;
import com.matrixone.apps.framework.ui.UIUtil;

import org.apache.commons.fileupload.FileItem;
import org.apache.commons.fileupload.FileItemFactory;
import org.apache.commons.fileupload.disk.DiskFileItemFactory;
import org.apache.commons.fileupload.servlet.ServletFileUpload;

@Path(DIGITAL_DATA_PACKAGE_EXTRACTION)
public class BOE_DigitalDataPackageExtractorRestService extends RestService
{
	public int BUFFER_SIZE = 256 * 1024; // 256 KB — better for large files (was 64 KB)
	private static final Logger LOGGER   = LoggerFactory.getLogger(BOE_DigitalDataPackageExtractorRestService.class);
	
	/**
	 * US4470059 Convert Dispatch Services Publish  Engineering API  
	 * to BOESystemIntegration 3DSpace to handle Reverse Proxy (Require Host)
	 * Method to get instance of BOE_OnDemandConfigService
	 * @param context
	 * @return
	 * @throws Exception
	 */
	private static BOE_DigitalDataPackageExtractorService getDigitalDataPackageExtractorService(matrix.db.Context context)
			throws Exception {
		try {
			Component component = ComponentFactory.getInstance(context, JBDTA_COMPONENT);
			return  (BOE_DigitalDataPackageExtractorService) component.getService(BOE_DigitalDataPackageExtractorService.class);
		} catch (Exception e) {
			LOGGER.error(EXCEPTION_IN_GET_DIGITAL_DATA_PACKAGE_EXTRACTION_SERVICE, e.getMessage());
			throw new Exception(e); 
		}	
	}
	

	@GET
	@Path(GET_PACKAGE_ATTRIBUTES)
	@Produces(MediaType.APPLICATION_JSON)
	/**
	 *  @return response in JSON format
	 *  @throws Exception  when operation fails
	 */
	public Response getPackageAttributes(@jakarta.ws.rs.core.Context HttpServletRequest request,
			 @DefaultValue(EMPTY) @QueryParam(ID) String strId) throws Exception  {
		Response res = null;
		try {
			boolean isSCMandatory = false;
			matrix.db.Context context = getAuthenticatedContext(request, isSCMandatory);
			BOE_DigitalDataPackageExtractorService service = getDigitalDataPackageExtractorService(context);
			String strOutput = (String)service.getPackageAttributes(context,strId); 
			res = Response.ok(strOutput).type(MediaType.APPLICATION_JSON).build();
		} catch (Exception e) {
			LOGGER.error(EXCEPTION_IN_GET_PACKAGE_ATTRIBUTES, e.getMessage());
			res = Response.status(Response.Status.INTERNAL_SERVER_ERROR).entity(Collections.singletonMap(ERROR, e.getMessage())).type(MediaType.APPLICATION_JSON).build();
		} 
		return res;
	}

	@GET
	@Path(GET_MDZIP_DOCS)
	@Produces(MediaType.APPLICATION_JSON)
	/**
	 *  @return response in JSON format
	 *  @throws Exception  when operation fails
	 */
	public Response getMDzipDocs(@jakarta.ws.rs.core.Context HttpServletRequest request) {
		Response res = null;
		try {
			boolean isSCMandatory = false;
			matrix.db.Context context = getAuthenticatedContext(request, isSCMandatory);
			BOE_DigitalDataPackageExtractorService service = getDigitalDataPackageExtractorService(context);
			String strOutput = (String)service.getMDzipDocs(context); 
			res = Response.ok(strOutput).type(MediaType.APPLICATION_JSON).build();
		} catch (Exception e) {
			LOGGER.error(EXCEPTION_IN_GET_MDZIP_DOCS, e.getMessage());
			res = Response.status(Response.Status.INTERNAL_SERVER_ERROR).entity(Collections.singletonMap(ERROR, e.getMessage())).type(MediaType.APPLICATION_JSON).build();
		} 
		return res;
	}
	
	@GET
	@Path(GET_SSC_RISK_DOCS)
	@Produces(MediaType.APPLICATION_JSON)
	/**
	 *  @return response in JSON format
	 *  @throws Exception  when operation fails
	 */
	public Response getSSCRiskDocs(@jakarta.ws.rs.core.Context HttpServletRequest request) {
		Response res = null;
		try {
			boolean isSCMandatory = false;
			matrix.db.Context context = getAuthenticatedContext(request, isSCMandatory);
			BOE_DigitalDataPackageExtractorService service = getDigitalDataPackageExtractorService(context);
			String strOutput = (String)service.getSSCRiskDocs(context); 
			res = Response.ok(strOutput).type(MediaType.APPLICATION_JSON).build();
		} catch (Exception e) {
			LOGGER.error(EXCEPTION_IN_GET_SSC_RISK_DOCS, e.getMessage());
			res = Response.status(Response.Status.INTERNAL_SERVER_ERROR).entity(Collections.singletonMap(ERROR, e.getMessage())).type(MediaType.APPLICATION_JSON).build();
		} 
		return res;
	}
	
	
	@GET
	@Path(GET_AUTOMATION_FRAMEWORK_CONFIG_SERVER_PROPERTIES)
	@Produces(MediaType.APPLICATION_JSON)
	/**
	 *  @return response in JSON format
	 *  @throws Exception  when operation fails
	 */
	public Response getAutomationFrameworkConfigServerProperties(@jakarta.ws.rs.core.Context HttpServletRequest request) {
		Response res = null;
		try {
			boolean isSCMandatory = false;
			matrix.db.Context context = getAuthenticatedContext(request, isSCMandatory);
			BOE_DigitalDataPackageExtractorService service = getDigitalDataPackageExtractorService(context);
			String strOutput = (String)service.getConfigurationServerPropertiesValue(context); 
			res = Response.ok(strOutput).type(MediaType.APPLICATION_JSON).build();
		} catch (Exception e) {
			LOGGER.error(EXCEPTION_IN_GET_AUTOMATION_FRAMEWORK_CONFIG_SERVER_PROPERTIES, e.getMessage());
			e.printStackTrace();
			res = Response.status(Response.Status.INTERNAL_SERVER_ERROR).entity(Collections.singletonMap(ERROR, e.getMessage())).type(MediaType.APPLICATION_JSON).build();
		} 
		return res;
	}
	
	@POST
	@Path(POST_REQUEST_TO_CREATE_MDZIP_DOCUMENT)
	@Produces(MediaType.APPLICATION_JSON)
	@Consumes(MediaType.MULTIPART_FORM_DATA)
	public Response postRequestToCreateMDzipDocument(@jakarta.ws.rs.core.Context HttpServletRequest request) {
		Response res = null;
		FileOutputStream out = null;
		boolean bFileNameNull = false;
		File directory = null;
		try
		{
			if (ServletFileUpload.isMultipartContent(request)) {
				FileItemFactory factory = new DiskFileItemFactory();
	            ServletFileUpload fileUpload = new ServletFileUpload(factory);
	            
				boolean isSCMandatory = false;
				matrix.db.Context context = getAuthenticatedContext(request, isSCMandatory);
				BOE_DigitalDataPackageExtractorService service = getDigitalDataPackageExtractorService(context);
				String sFilePath = context.createWorkspace();
				String sFileLocation = null;
				String sFileLocationTemp = null;
				InputStream sFileContent = null;
    			String sFileName = null;
    			String sTempFileName = null;
    			int read = 0;
    			byte[] bytes = null;
    			Map<String,String> paramMap = new HashMap<String,String>();
    			paramMap.put(FILE_PATH, sFilePath);
    			List<FileItem> items = fileUpload.parseRequest(request);
                if (items != null) {
                    Iterator<FileItem> iter = items.iterator();
                    FileItem fItem = null;
                    String sFieldName = null;
                    String sFieldValue = null;
                    /*
                     * Return true if the instance represents a simple form
                     * field. Return false if it represents an uploaded file.
                     */
                    while (iter.hasNext()) {
                    	fItem = iter.next();
                        sFieldName = fItem.getFieldName();
                        sFieldValue = fItem.getString();
                        if (fItem.isFormField()) {
                        	if (sFieldName.equals(STD_ITEM_FILE_NAME))
                            {
                            	sFileName = sFieldValue;
                            } else {
                            	paramMap.put(sFieldName, sFieldValue);
                            }
                            
                        } else {
                        	sFileContent = fItem.getInputStream();
                        	if(sFileName==null || sFileName.equals(EMPTY)) {
	                        	bFileNameNull = true;
	                        	sTempFileName = TEMP_FILE_NAME;
	                        	
	                        	sFileLocationTemp = sFilePath + FORWARD_SLASH + sTempFileName;
	                        	
	                        	directory = new File(sFilePath);
	                        	if (!directory.exists()) {
	                        		directory.mkdir();
	                        	}
                            	
                                try {
                					read = 0;
                					bytes = new byte[BUFFER_SIZE];
                	
                					out = new FileOutputStream(new File(sFileLocationTemp));
                					while ((read = sFileContent.read(bytes)) != -1) {
                						out.write(bytes, 0, read);
                					}
                					out.flush();
                	
                				} catch (IOException e) {
                					System.out.println(EXCEPTION_IN_POST_REQUEST_TO_CREATE_MDZIP_DOCUMENT_ON_FILE_TRANSFER + e.getMessage());
									res = Response.status(Response.Status.INTERNAL_SERVER_ERROR).entity(Collections.singletonMap(ERROR, e.getMessage())).type(MediaType.APPLICATION_JSON).build();
                				} finally {
                					if (out != null) {
                						out.close();
                					}
                				}
                                
                                paramMap.put(STD_ITEM_FILE, sFileLocationTemp);  
                                paramMap.put(FILE_PATH, sFilePath);
                                paramMap.put(FILE_NAME, sFileName);
	                        	
                        	} else {
                        		sFileLocation = sFilePath + FORWARD_SLASH + sFileName;
                            	
                                try {
                					read = 0;
                					bytes = new byte[BUFFER_SIZE];
                	
                					out = new FileOutputStream(new File(sFileLocation));
                					while ((read = sFileContent.read(bytes)) != -1) {
                						out.write(bytes, 0, read);
                					}
                					out.flush();
                	
                				} catch (IOException e) {
                					System.out.println(EXCEPTION_IN_POST_REQUEST_TO_CREATE_MDZIP_DOCUMENT_ON_FILE_TRANSFER + e.getMessage());
									res = Response.status(Response.Status.INTERNAL_SERVER_ERROR).entity(Collections.singletonMap(ERROR, e.getMessage())).type(MediaType.APPLICATION_JSON).build();
        							
                				} finally {
                					if (out != null) {
                						out.close();
                					}
                				}
                                
                                paramMap.put(STD_ITEM_FILE, sFileLocation);  
                                paramMap.put(FILE_PATH, sFilePath);
                                paramMap.put(FILE_NAME, sFileName);
                        	}
                        }
                    }
                    
                    if(bFileNameNull && sFileName!=null && sTempFileName!=null) {
       	             
                    	sFileLocation = sFilePath + FORWARD_SLASH + sFileName;
						
						directory = new File(sFilePath);
						if (!directory.exists()) {
							directory.mkdir();
						}
						
						try {
                    		File fileTempExcel = new File(sFileLocationTemp); 
                    		File fileRenameExcel = new File(sFileLocation); 
                    		boolean flag = fileTempExcel.renameTo(fileRenameExcel); 
                    		if (flag == true) { 
                                System.out.println(FILE_SUCCESSFULLY_RENAMED); 
                            } 
                            else { 
                                System.out.println(FILE_RENAME_OPERATION_FAILED); 
                            }

                    	} catch (Exception e) {
                    		System.out.println(EXCEPTION_IN_POST_REQUEST_TO_CREATE_MDZIP_DOCUMENT_ON_FILE_RENAME + e.getMessage());
							res = Response.status(Response.Status.INTERNAL_SERVER_ERROR).entity(Collections.singletonMap(ERROR, e.getMessage())).type(MediaType.APPLICATION_JSON).build();
                    	}
						paramMap.put(STD_ITEM_FILE, sFileLocation);
						paramMap.put(FILE_PATH, sFilePath);
						paramMap.put(FILE_NAME, sFileName);
	              }
                        
                }
                
    			String strOutput = (String)service.postRequestToCreateMDzipDocument(context,paramMap); 
    			res = Response.ok(strOutput).type(MediaType.APPLICATION_JSON).build();
    			
			}
			
		}
		catch (Exception e)
		{
			System.out.println(EXCEPTION_IN_POST_REQUEST_TO_CREATE_MDZIP_DOCUMENT + e.getMessage());
			res = Response.status(Response.Status.INTERNAL_SERVER_ERROR).entity(Collections.singletonMap(ERROR, e.getMessage())).type(MediaType.APPLICATION_JSON).build();
			
		}
		return res;
	}
	
	@POST
	@Path(POST_REQUEST_TO_EXTRACT_3DXML_STEP_XML_MANIFEST)
	@Produces(MediaType.APPLICATION_JSON)
	@Consumes(MediaType.MULTIPART_FORM_DATA)
	public Response postRequestToExtract3DXMLStepXMLManifest(@jakarta.ws.rs.core.Context HttpServletRequest request) {
		Response res = null;
		FileOutputStream out = null;
		boolean bFileNameNull = false;
		File directory = null;
		try
		{
			if (ServletFileUpload.isMultipartContent(request)) {
				FileItemFactory factory = new DiskFileItemFactory();
	            ServletFileUpload fileUpload = new ServletFileUpload(factory);
	            
				boolean isSCMandatory = false;
				matrix.db.Context context = getAuthenticatedContext(request, isSCMandatory);
				BOE_DigitalDataPackageExtractorService service = getDigitalDataPackageExtractorService(context);
				String sFilePath = context.createWorkspace();
				String sFileLocation = null;
				String sFileLocationTemp = null;
				InputStream sFileContent = null;
    			String sFileName = null;
    			String sTempFileName = null;
    			int read = 0;
    			byte[] bytes = null;
    			Map<String,String> paramMap = new HashMap<String,String>();
    			paramMap.put(FILE_PATH, sFilePath);
    			List<FileItem> items = fileUpload.parseRequest(request);
                if (items != null) {
                    Iterator<FileItem> iter = items.iterator();
                    FileItem fItem = null;
                    String sFieldName = null;
                    String sFieldValue = null;
                    /*
                     * Return true if the instance represents a simple form
                     * field. Return false if it represents an uploaded file.
                     */
                    while (iter.hasNext()) {
                    	fItem = iter.next();
                        sFieldName = fItem.getFieldName();
                        sFieldValue = fItem.getString();
                        if (fItem.isFormField()) {
                        	if (sFieldName.equals(STD_ITEM_FILE_NAME))
                            {
                            	sFileName = sFieldValue;
                            } else {
                            	paramMap.put(sFieldName, sFieldValue);
                            }
                            
                        } else {
                        	sFileContent = fItem.getInputStream();
                        	if(sFileName==null || sFileName.equals(EMPTY)) {
	                        	bFileNameNull = true;
	                        	sTempFileName = TEMP_FILE_NAME;
	                        	
	                        	sFileLocationTemp = sFilePath + FORWARD_SLASH + sTempFileName;
	                        	
	                        	directory = new File(sFilePath);
	                        	if (!directory.exists()) {
	                        		directory.mkdir();
	                        	}
                            	
                                try {
                					read = 0;
                					bytes = new byte[BUFFER_SIZE];
                	
                					out = new FileOutputStream(new File(sFileLocationTemp));
                					while ((read = sFileContent.read(bytes)) != -1) {
                						out.write(bytes, 0, read);
                					}
                					out.flush();
                	
                				} catch (IOException e) {
                					System.out.println(EXCEPTION_IN_POST_REQUEST_TO_EXTRACT_3DXML_STEP_XML_MANIFEST_ON_FILE_TRANSFER + e.getMessage());
									res = Response.status(Response.Status.INTERNAL_SERVER_ERROR).entity(Collections.singletonMap(ERROR, e.getMessage())).type(MediaType.APPLICATION_JSON).build();
                				} finally {
                					if (out != null) {
                						out.close();
                					}
                				}
                                
                                paramMap.put(STD_ITEM_FILE, sFileLocationTemp);  
                                paramMap.put(FILE_PATH, sFilePath);
                                paramMap.put(FILE_NAME, sFileName);
	                        	
                        	} else {
                        		sFileLocation = sFilePath + FORWARD_SLASH + sFileName;
                            	
                                try {
                					read = 0;
                					bytes = new byte[BUFFER_SIZE];
                	
                					out = new FileOutputStream(new File(sFileLocation));
                					while ((read = sFileContent.read(bytes)) != -1) {
                						out.write(bytes, 0, read);
                					}
                					out.flush();
                	
                				} catch (IOException e) {
                					System.out.println(EXCEPTION_IN_POST_REQUEST_TO_EXTRACT_3DXML_STEP_XML_MANIFEST_ON_FILE_TRANSFER + e.getMessage());
									res = Response.status(Response.Status.INTERNAL_SERVER_ERROR).entity(Collections.singletonMap(ERROR, e.getMessage())).type(MediaType.APPLICATION_JSON).build();
        							
                				} finally {
                					if (out != null) {
                						out.close();
                					}
                				}
                                
                                paramMap.put(STD_ITEM_FILE, sFileLocation);  
                                paramMap.put(FILE_PATH, sFilePath);
                                paramMap.put(FILE_NAME, sFileName);
                        	}
                        }
                    }
                    
                    if(bFileNameNull && sFileName!=null && sTempFileName!=null) {
       	             
                    	sFileLocation = sFilePath + FORWARD_SLASH + sFileName;
						
						directory = new File(sFilePath);
						if (!directory.exists()) {
							directory.mkdir();
						}
						
						try {
                    		File fileTempExcel = new File(sFileLocationTemp); 
                    		File fileRenameExcel = new File(sFileLocation); 
                    		boolean flag = fileTempExcel.renameTo(fileRenameExcel); 
                    		if (flag == true) { 
                                System.out.println(FILE_SUCCESSFULLY_RENAMED); 
                            } 
                            else { 
                                System.out.println(FILE_RENAME_OPERATION_FAILED); 
                            }

                    	} catch (Exception e) {
                    		System.out.println(EXCEPTION_IN_POST_REQUEST_TO_EXTRACT_3DXML_STEP_XML_MANIFEST_ON_FILE_RENAME + e.getMessage());
							res = Response.status(Response.Status.INTERNAL_SERVER_ERROR).entity(Collections.singletonMap(ERROR, e.getMessage())).type(MediaType.APPLICATION_JSON).build();
                    	}
						paramMap.put(STD_ITEM_FILE, sFileLocation);
						paramMap.put(FILE_PATH, sFilePath);
						paramMap.put(FILE_NAME, sFileName);
	              }
                        
                }
                
    			String strOutput = (String)service.postRequestToExtract3DXMLStepXMLManifest(context,paramMap); 
    			res = Response.ok(strOutput).type(MediaType.APPLICATION_JSON).build();
    			
			}
			
		}
		catch (Exception e)
		{
			System.out.println(EXCEPTION_IN_POST_REQUEST_TO_EXTRACT_3DXML_STEP_XML_MANIFEST + e.getMessage());
			res = Response.status(Response.Status.INTERNAL_SERVER_ERROR).entity(Collections.singletonMap(ERROR, e.getMessage())).type(MediaType.APPLICATION_JSON).build();
			
		}
		return res;
	}
	
	
	@GET
	@Path(GET_PACKAGE_MANIFEST_DATA)
	@Produces(MediaType.APPLICATION_JSON)
	public Response getPackagesManifestData(@jakarta.ws.rs.core.Context HttpServletRequest request) {
		Response res = null;
		try
		{
			boolean isSCMandatory = false;
			matrix.db.Context context = getAuthenticatedContext(request, isSCMandatory);
			BOE_DigitalDataPackageExtractorService service = getDigitalDataPackageExtractorService(context);
			String strOutput = null;
			strOutput = (String)service.getPackagesManifestData(context);
			res = Response.ok(strOutput).type(MediaType.APPLICATION_JSON).build();
		}
		catch (Exception e)
		{
			System.out.println(EXCEPTION_IN_GET_PACKAGE_MANIFEST_DATA + e.getMessage());
			res = Response.status(Response.Status.INTERNAL_SERVER_ERROR).entity(Collections.singletonMap(ERROR, e.getMessage())).type(MediaType.APPLICATION_JSON).build();
		}
		return res;
	}
	
	@GET
	@Path(GET_PUBLICATION_DATA_ROUTE_INFO)
	@Produces(MediaType.APPLICATION_JSON)
	public Response getPublicationDataRoutesInfo(@jakarta.ws.rs.core.Context HttpServletRequest request) {
		Response res = null;
		try
		{
			boolean isSCMandatory = false;
			matrix.db.Context context = getAuthenticatedContext(request, isSCMandatory);
			BOE_DigitalDataPackageExtractorService service = getDigitalDataPackageExtractorService(context);
			String strOutput = null;
			strOutput = (String)service.getPublicationDataRoutesInfo(context);
			res = Response.ok(strOutput).type(MediaType.APPLICATION_JSON).build();
		}
		catch (Exception e)
		{
			System.out.println(EXCEPTION_IN_GET_PUBLICATION_DATA_ROUTE_INFO + e.getMessage());
			res = Response.status(Response.Status.INTERNAL_SERVER_ERROR).entity(Collections.singletonMap(ERROR, e.getMessage())).type(MediaType.APPLICATION_JSON).build();
		}
		return res;
	}
	
	
	@PUT
	@Path(UPDATE_DDP_IMPORT_STATUS)
	@Produces(MediaType.APPLICATION_JSON)
	public Response updateDDPImportStatus(@jakarta.ws.rs.core.Context HttpServletRequest request,String strPayload) throws Exception  {
		Response res = null;
		try
		{
			boolean isSCMandatory = false;
			matrix.db.Context context = getAuthenticatedContext(request, isSCMandatory);
			BOE_DigitalDataPackageExtractorService service = getDigitalDataPackageExtractorService(context);
			
			JsonReader jsonReader = Json.createReader(new StringReader(strPayload));
			JsonObject jsonObject = jsonReader.readObject(); 
			String strOutput = null;
			String strId = (String)jsonObject.getString(ID);
			String strStatus = (String)jsonObject.getString("status");
			strOutput = (String)service.updateDDPImportStatus(context, strId, strStatus);
			res = Response.ok(strOutput).type(MediaType.APPLICATION_JSON).build();
		}
		catch (Exception e)
		{
			System.out.println(EXCEPTION_IN_UPDATE_DDP_IMPORT_STATUS + e.getMessage());
			res = Response.status(Response.Status.INTERNAL_SERVER_ERROR).entity(Collections.singletonMap(ERROR, e.getMessage())).type(MediaType.APPLICATION_JSON).build();
		}
		return res;
	}
	
	@PUT
	@Path(CHECK_CLASSES_BEFORE_DELETE_PACKAGE_OR_PUBLICATIONS)
	@Produces(MediaType.APPLICATION_JSON)
	public Response checkClassesBeforeDeletePackageOrPublications(@jakarta.ws.rs.core.Context HttpServletRequest request,String strPayload) throws Exception  {
		Response res = null;
		try
		{
			boolean isSCMandatory = false;
			matrix.db.Context context = getAuthenticatedContext(request, isSCMandatory);
			BOE_DigitalDataPackageExtractorService service = getDigitalDataPackageExtractorService(context);
			
			JsonReader jsonReader = Json.createReader(new StringReader(strPayload));
			JsonObject jsonObject = jsonReader.readObject(); 
			String strOutput = null;
			String strId = (String)jsonObject.getString(ID);
			String strState = (String)jsonObject.getString(STATE);
			
			strOutput = (String)service.checkClassesBeforeDeletePackageOrPublications(context, strId, strState);
			res = Response.ok(strOutput).type(MediaType.APPLICATION_JSON).build();
		}
		catch (Exception e)
		{
			System.out.println(EXCEPTION_IN_CHECK_CLASSES_BEFORE_DELETE_PACKAGE_OR_PUBLICATIONS + e.getMessage());
			res = Response.status(Response.Status.INTERNAL_SERVER_ERROR).entity(Collections.singletonMap(ERROR, e.getMessage())).type(MediaType.APPLICATION_JSON).build();
		}
		return res;
	}
	
	@PUT
	@Path(ALLOW_TO_PUBLISH_CONTENT)
	@Produces(MediaType.APPLICATION_JSON)
	public Response allowToPublishContent(@jakarta.ws.rs.core.Context HttpServletRequest request,String strPayload) throws Exception  {
		Response res = null;
		try
		{
			boolean isSCMandatory = false;
			matrix.db.Context context = getAuthenticatedContext(request, isSCMandatory);
			BOE_DigitalDataPackageExtractorService service = getDigitalDataPackageExtractorService(context);
			
			JsonReader jsonReader = Json.createReader(new StringReader(strPayload));
			JsonObject jsonObject = jsonReader.readObject(); 
			String strOutput = null;
			String strId = (String)jsonObject.getString(ID);
			
			strOutput = (String)service.allowToPublishContent(context, strId);
			res = Response.ok(strOutput).type(MediaType.APPLICATION_JSON).build();
		}
		catch (Exception e)
		{
			System.out.println(EXCEPTION_IN_ALLOW_TO_PUBLISH_CONTENT + e.getMessage());
			res = Response.status(Response.Status.INTERNAL_SERVER_ERROR).entity(Collections.singletonMap(ERROR, e.getMessage())).type(MediaType.APPLICATION_JSON).build();
		}
		return res;
	}
	
	@PUT
	@Path(SUBMIT_FOR_AUTO_IMPORT)
	@Produces(MediaType.APPLICATION_JSON)
	public Response submitForAutoImport(@jakarta.ws.rs.core.Context HttpServletRequest request,String strPayload) throws Exception  {
		Response res = null;
		try
		{
			boolean isSCMandatory = false;
			matrix.db.Context context = getAuthenticatedContext(request, isSCMandatory);
			BOE_DigitalDataPackageExtractorService service = getDigitalDataPackageExtractorService(context);
			
			JsonReader jsonReader = Json.createReader(new StringReader(strPayload));
			JsonObject jsonObject = jsonReader.readObject(); 
			String strOutput = null;
			String strId = (String)jsonObject.getString(ID);
			String strTimeZonePref = (String)jsonObject.getString(TIME_ZONE_PREF);
			strOutput = (String)service.submitForAutoImport(context, strId,strTimeZonePref);
			res = Response.ok(strOutput).type(MediaType.APPLICATION_JSON).build();
		}
		catch (Exception e)
		{
			System.out.println(EXCEPTION_IN_SUBMIT_FOR_AUTO_IMPORT + e.getMessage());
			res = Response.status(Response.Status.INTERNAL_SERVER_ERROR).entity(Collections.singletonMap(ERROR, e.getMessage())).type(MediaType.APPLICATION_JSON).build();
		}
		return res;
	}
	
	@PUT
	@Path(REJECT_DDP)
	@Produces(MediaType.APPLICATION_JSON)
	public Response rejectDDP(@jakarta.ws.rs.core.Context HttpServletRequest request,String strPayload) throws Exception  {
		Response res = null;
		try
		{
			boolean isSCMandatory = false;
			matrix.db.Context context = getAuthenticatedContext(request, isSCMandatory);
			BOE_DigitalDataPackageExtractorService service = getDigitalDataPackageExtractorService(context);
			
			JsonReader jsonReader = Json.createReader(new StringReader(strPayload));
			JsonObject jsonObject = jsonReader.readObject(); 
			String strOutput = null;
			String strId = (String)jsonObject.getString(ID);
			String strTimeZonePref = (String)jsonObject.getString(TIME_ZONE_PREF);
			
			strOutput = (String)service.rejectDDP(context, strId, strTimeZonePref);
			res = Response.ok(strOutput).type(MediaType.APPLICATION_JSON).build();
		}
		catch (Exception e)
		{
			System.out.println(EXCEPTION_IN_REJECT_DDP + e.getMessage());
			res = Response.status(Response.Status.INTERNAL_SERVER_ERROR).entity(Collections.singletonMap(ERROR, e.getMessage())).type(MediaType.APPLICATION_JSON).build();
		}
		return res;
	}
	
	@PUT
	@Path(SUBMIT_FOR_IMPORT)
	@Produces(MediaType.APPLICATION_JSON)
	public Response submitForImport(@jakarta.ws.rs.core.Context HttpServletRequest request,String strPayload) throws Exception  {
		Response res = null;
		try
		{
			boolean isSCMandatory = false;
			matrix.db.Context context = getAuthenticatedContext(request, isSCMandatory);
			BOE_DigitalDataPackageExtractorService service = getDigitalDataPackageExtractorService(context);
			
			JsonReader jsonReader = Json.createReader(new StringReader(strPayload));
			JsonObject jsonObject = jsonReader.readObject(); 
			String strOutput = null;
			String strId = (String)jsonObject.getString(ID);
			String strTimeZonePref = (String)jsonObject.getString(TIME_ZONE_PREF);
			strOutput = (String)service.submitForImport(context, strId,strTimeZonePref);
			res = Response.ok(strOutput).type(MediaType.APPLICATION_JSON).build();
		}
		catch (Exception e)
		{
			System.out.println(EXCEPTION_IN_SUBMIT_FOR_IMPORT + e.getMessage());
			res = Response.status(Response.Status.INTERNAL_SERVER_ERROR).entity(Collections.singletonMap(ERROR, e.getMessage())).type(MediaType.APPLICATION_JSON).build();
		}
		return res;
	}
	
	@PUT
	@Path(DXML_IMPORTED_MANUALLY)
	@Produces(MediaType.APPLICATION_JSON)
	public Response dxmlImportedManually(@jakarta.ws.rs.core.Context HttpServletRequest request,String strPayload) throws Exception  {
		Response res = null;
		try
		{
			boolean isSCMandatory = false;
			matrix.db.Context context = getAuthenticatedContext(request, isSCMandatory);
			BOE_DigitalDataPackageExtractorService service = getDigitalDataPackageExtractorService(context);
			
			JsonReader jsonReader = Json.createReader(new StringReader(strPayload));
			JsonObject jsonObject = jsonReader.readObject(); 
			String strOutput = null;
			String strId = (String)jsonObject.getString(ID);
			String strTimeZonePref = (String)jsonObject.getString(TIME_ZONE_PREF);
			strOutput = (String)service.dxmlImportedManually(context, strId,strTimeZonePref);
			res = Response.ok(strOutput).type(MediaType.APPLICATION_JSON).build();
		}
		catch (Exception e)
		{
			System.out.println(EXCEPTION_IN_DXML_IMPORTED_MANUALLY + e.getMessage());
			res = Response.status(Response.Status.INTERNAL_SERVER_ERROR).entity(Collections.singletonMap(ERROR, e.getMessage())).type(MediaType.APPLICATION_JSON).build();
		}
		return res;
	}
	
	@PUT
	@Path(UPDATE_MODEL_MANIFEST_WITH_DATA_TYPE)
	@Produces(MediaType.APPLICATION_JSON)
	public Response updateModelManifestWithDataType(@jakarta.ws.rs.core.Context HttpServletRequest request,String strPayload) throws Exception  {
		Response res = null;
		try
		{
			boolean isSCMandatory = false;
			matrix.db.Context context = getAuthenticatedContext(request, isSCMandatory);
			BOE_DigitalDataPackageExtractorService service = getDigitalDataPackageExtractorService(context);
			Map<String, String> mpParamMAP = new HashMap<String, String>();
			JsonReader jsonReader = Json.createReader(new StringReader(strPayload));
			JsonObject jsonObject = jsonReader.readObject(); 
			String strOutput = null;
			String strPackageId = (String)jsonObject.getString(PACKAGE_ID);
			String strId = (String)jsonObject.getString(ID);
			String strName = (String)jsonObject.getString(NAME);
			String strModelName = (String)jsonObject.getString(MODEL_NAME);
			
			if(UIUtil.isNotNullAndNotEmpty(strId)) {
				mpParamMAP.put(PACKAGE_ID, strPackageId);
				mpParamMAP.put(ID, strId);
				mpParamMAP.put(NAME, strName);
				mpParamMAP.put(MODEL_NAME, strModelName);
				strOutput = (String)service.updateModelManifestWithDataType(context, mpParamMAP);
				res = Response.ok(strOutput).type(MediaType.APPLICATION_JSON).build();
			}
			else {
				res = Response.status(Response.Status.BAD_REQUEST).entity(MISSING_REQUIRED_FIELD_ID).type(MediaType.TEXT_PLAIN).build();
			}
		}
		catch (Exception e)
		{
			System.out.println(EXCEPTION_IN_UPDATE_MODEL_MANIFEST_WITH_DATA_TYPE + e.getMessage());
			res = Response.status(Response.Status.INTERNAL_SERVER_ERROR).entity(Collections.singletonMap(ERROR, e.getMessage())).type(MediaType.APPLICATION_JSON).build();
		}
		return res;
	}
	
	@PUT
	@Path(SET_PACKAGE_OR_PUBLICATION_ORG)
	@Produces(MediaType.APPLICATION_JSON)
	public Response setPackageOrPublicationORG(@jakarta.ws.rs.core.Context HttpServletRequest request,String strPayload) throws Exception  {
		Response res = null;
		try
		{
			boolean isSCMandatory = false;
			matrix.db.Context context = getAuthenticatedContext(request, isSCMandatory);
			BOE_DigitalDataPackageExtractorService service = getDigitalDataPackageExtractorService(context);
			
			JsonReader jsonReader = Json.createReader(new StringReader(strPayload));
			JsonObject jsonObject = jsonReader.readObject(); 
			String strOutput = null;
			String strId = (String)jsonObject.getString(ID);
			String strReceivingOrganizationName = (String)jsonObject.getString(RECEIVING_ORGANIZATION_NAME);
			String strFilterByParts = (String)jsonObject.getString(FILTER_BY_PARTS);
			String strConsumingApplication = (String)jsonObject.getString(CONSUMING_APPLICATION);
			
			strOutput = (String)service.setPackageOrPublicationORG(context, strId,strReceivingOrganizationName,strFilterByParts,strConsumingApplication);
			res = Response.ok(strOutput).type(MediaType.APPLICATION_JSON).build();
		}
		catch (Exception e)
		{
			System.out.println(EXCEPTION_IN_SET_PACKAGE_OR_PUBLICATION_ORG + e.getMessage());
			res = Response.status(Response.Status.INTERNAL_SERVER_ERROR).entity(Collections.singletonMap(ERROR, e.getMessage())).type(MediaType.APPLICATION_JSON).build();
		}
		return res;
	}
	
	
	@GET
	@Path(GET_INSTANCE_REF_HAS_CHILD_PART)
	@Produces(MediaType.APPLICATION_JSON)
	public Response getInstanceRefHasChildPart(@jakarta.ws.rs.core.Context HttpServletRequest request,
			 @DefaultValue(EMPTY) @QueryParam(ID) String strId) throws Exception  {
		Response res = null;
		try
		{
			boolean isSCMandatory = false;
			matrix.db.Context context = getAuthenticatedContext(request, isSCMandatory);
			BOE_DigitalDataPackageExtractorService service = getDigitalDataPackageExtractorService(context);
			String strOutput = null;
			strOutput = (String)service.getInstanceRefHasChildPart(context, strId);
			res = Response.ok(strOutput).type(MediaType.APPLICATION_JSON).build();
		}
		catch (Exception e)
		{
			System.out.println(EXCEPTION_IN_GET_INSTANCE_REF_HAS_CHILD_PART + e.getMessage());
			res = Response.status(Response.Status.INTERNAL_SERVER_ERROR).entity(Collections.singletonMap(ERROR, e.getMessage())).type(MediaType.APPLICATION_JSON).build();
		}
		return res;
	}
	
	@GET
	@Path(GET_PACKAGE_CONTENTS)
	@Produces(MediaType.APPLICATION_JSON)
	public Response getPackageContents(@jakarta.ws.rs.core.Context HttpServletRequest request,
			 @DefaultValue(EMPTY) @QueryParam(ID) String strId) throws Exception  {
		Response res = null;
		try
		{
			boolean isSCMandatory = false;
			matrix.db.Context context = getAuthenticatedContext(request, isSCMandatory);
			BOE_DigitalDataPackageExtractorService service = getDigitalDataPackageExtractorService(context);
			String strOutput = null;
			strOutput = (String)service.getPackageContents(context, strId);
			res = Response.ok(strOutput).type(MediaType.APPLICATION_JSON).build();
		}
		catch (Exception e)
		{
			System.out.println(EXCEPTION_IN_GET_PACKAGE_CONTENTS + e.getMessage());
			res = Response.status(Response.Status.INTERNAL_SERVER_ERROR).entity(Collections.singletonMap(ERROR, e.getMessage())).type(MediaType.APPLICATION_JSON).build();
		}
		return res;
	}
	
	@GET
	@Path(GET_OBJECT_DETAILS)
	@Produces(MediaType.APPLICATION_JSON)
	public Response getObjectdetails(@jakarta.ws.rs.core.Context HttpServletRequest request,
			@DefaultValue(EMPTY) @QueryParam(ID) String strId) throws Exception  {
		Response res = null;
		try
		{
			boolean isSCMandatory = false;
			matrix.db.Context context = getAuthenticatedContext(request, isSCMandatory);
			BOE_DigitalDataPackageExtractorService service = getDigitalDataPackageExtractorService(context);
			String strOutput = null;
			strOutput = (String)service.getObjectdetails(context, strId);
			res = Response.ok(strOutput).type(MediaType.APPLICATION_JSON).build();
		}
		catch (Exception e)
		{
			System.out.println(EXCEPTION_IN_GET_OBJECT_DETAILS + e.getMessage());
			res = Response.status(Response.Status.INTERNAL_SERVER_ERROR).entity(Collections.singletonMap(ERROR, e.getMessage())).type(MediaType.APPLICATION_JSON).build();
		}
		return res;
	}
	
	
	@GET
	@Path(GET_PART_DERIVED_OUTPUT_FILES)
	@Produces(MediaType.APPLICATION_JSON)
	public Response getPartDerivedOutputFiles(@jakarta.ws.rs.core.Context HttpServletRequest request,
			 @DefaultValue(EMPTY) @QueryParam(ID) String strId,
			 @DefaultValue(EMPTY) @QueryParam(TIME_ZONE_PREF) String timeZonePref) throws Exception  {
		Response res = null;
		try
		{
			boolean isSCMandatory = false;
			matrix.db.Context context = getAuthenticatedContext(request, isSCMandatory);
			BOE_DigitalDataPackageExtractorService service = getDigitalDataPackageExtractorService(context);
			String strOutput = null;
			strOutput = (String)service.getPartDerivedOutputFiles(context, strId,timeZonePref);
			res = Response.ok(strOutput).type(MediaType.APPLICATION_JSON).build();
		}
		catch (Exception e)
		{
			System.out.println(EXCEPTION_IN_GET_PART_DERIVED_OUTPUT_FILES + e.getMessage());
			res = Response.status(Response.Status.INTERNAL_SERVER_ERROR).entity(Collections.singletonMap(ERROR, e.getMessage())).type(MediaType.APPLICATION_JSON).build();
		}
		return res;
	}
	
	
	@GET
	@Path(GET_PACKAGE_ID)
	@Produces(MediaType.APPLICATION_JSON)
	public Response getPackageId(@jakarta.ws.rs.core.Context HttpServletRequest request,
			 @DefaultValue(EMPTY) @QueryParam(TITLE) String strTitle) throws Exception  {
		Response res = null;
		try
		{
			boolean isSCMandatory = false;
			matrix.db.Context context = getAuthenticatedContext(request, isSCMandatory);
			BOE_DigitalDataPackageExtractorService service = getDigitalDataPackageExtractorService(context);
			String strOutput = null;
			strOutput = (String)service.getPackageId(context, strTitle);
			res = Response.ok(strOutput).type(MediaType.APPLICATION_JSON).build();
		}
		catch (Exception e)
		{
			System.out.println(EXCEPTION_IN_GET_PACKAGE_ID + e.getMessage());
			res = Response.status(Response.Status.INTERNAL_SERVER_ERROR).entity(Collections.singletonMap(ERROR, e.getMessage())).type(MediaType.APPLICATION_JSON).build();
		}
		return res;
	}
	
	
	@GET
	@Path(GET_PACKAGE_ID_FROM_NAME)
	@Produces(MediaType.APPLICATION_JSON)
	public Response getPackageIdFromName(@jakarta.ws.rs.core.Context HttpServletRequest request,
			 @DefaultValue(EMPTY) @QueryParam(NAME) String strName) throws Exception  {
		Response res = null;
		try
		{
			boolean isSCMandatory = false;
			matrix.db.Context context = getAuthenticatedContext(request, isSCMandatory);
			BOE_DigitalDataPackageExtractorService service = getDigitalDataPackageExtractorService(context);
			String strOutput = null;
			strOutput = (String)service.getPackageIdFromName(context, strName);
			res = Response.ok(strOutput).type(MediaType.APPLICATION_JSON).build();
		}
		catch (Exception e)
		{
			System.out.println(EXCEPTION_IN_GET_PACKAGE_ID_FROM_NAME + e.getMessage());
			res = Response.status(Response.Status.INTERNAL_SERVER_ERROR).entity(Collections.singletonMap(ERROR, e.getMessage())).type(MediaType.APPLICATION_JSON).build();
		}
		return res;
	}
	
	@POST
	@Path(VALIDATE_UPLOADED_PARTS_ZIP_FILE)
	@Produces(MediaType.APPLICATION_JSON)
	@Consumes(MediaType.MULTIPART_FORM_DATA)
	public Response validateUploadedPartsZipFile(@jakarta.ws.rs.core.Context HttpServletRequest request) throws Exception  {
		Response res = null;
		FileOutputStream out = null;
		boolean bFileNameNull = false;
		File directory = null;
		try
		{
			if (ServletFileUpload.isMultipartContent(request)) {
				FileItemFactory factory = new DiskFileItemFactory();
	            ServletFileUpload fileUpload = new ServletFileUpload(factory);
	            
				boolean isSCMandatory = false;
				matrix.db.Context context = getAuthenticatedContext(request, isSCMandatory);
				BOE_DigitalDataPackageExtractorService service = getDigitalDataPackageExtractorService(context);
				String sFilePath = context.createWorkspace();
				String sFileLocation = null;
				String sFileLocationTemp = null;
				InputStream sFileContent = null;
    			String sFileName = null;
    			String sTempFileName = null;
    			int read = 0;
    			byte[] bytes = null;
    			
    			Map<String,String> paramMap = new HashMap<String,String>();
    			paramMap.put(FILE_PATH, sFilePath);
    			List<FileItem> items = fileUpload.parseRequest(request);
                if (items != null) {
                    Iterator<FileItem> iter = items.iterator();
                    FileItem fItem = null;
                    String sFieldName = null;
                    String sFieldValue = null;
                    /*
                     * Return true if the instance represents a simple form
                     * field. Return false if it represents an uploaded file.
                     */
                    while (iter.hasNext()) {
                    	fItem = iter.next();
                        sFieldName = fItem.getFieldName();
                        sFieldValue = fItem.getString();
                        if (fItem.isFormField()) {
                        	if (sFieldName.equals(FILE_NAME))
                            {
                            	sFileName = sFieldValue;
                            	
                            } else {
                            	paramMap.put(sFieldName, sFieldValue);
                            	
                            }
                            
                        } else {
                        	
                        	sFileContent = fItem.getInputStream();
                        	if(sFileName==null || sFileName.equals(EMPTY)) {
	                        	bFileNameNull = true;
	                        	sTempFileName = TEMP_FILE_NAME;
	                        	
	                        	sFileLocationTemp = sFilePath + FORWARD_SLASH + sTempFileName;
	                        	
	                        	directory = new File(sFilePath);
	                        	if (!directory.exists()) {
	                        		directory.mkdir();
	                        	}
                            	
                                try {
                					read = 0;
                					bytes = new byte[BUFFER_SIZE];
                	
                					out = new FileOutputStream(new File(sFileLocationTemp));
                					while ((read = sFileContent.read(bytes)) != -1) {
                						out.write(bytes, 0, read);
                					}
                					out.flush();
                	
                				} catch (IOException e) {
                					System.out.println(EXCEPTION_IN_VALIDATE_UPLOADED_PARTS_ZIP_FILE_ON_FILE_TRASFER + e.getMessage());
									res = Response.status(Response.Status.INTERNAL_SERVER_ERROR).entity(Collections.singletonMap(ERROR, e.getMessage())).type(MediaType.APPLICATION_JSON).build();
                				} finally {
                					if (out != null) {
                						out.close();
                					}
                				}
                                paramMap.put(STD_ITEM_FILE, sFileLocationTemp);  
                                paramMap.put(FILE_PATH, sFilePath);
                                paramMap.put(FILE_NAME, sFileName);
	                        	
                        	} else {
                        		sFileLocation = sFilePath + FORWARD_SLASH + sFileName;
                            	
                                try {
                					read = 0;
                					bytes = new byte[BUFFER_SIZE];
                	
                					out = new FileOutputStream(new File(sFileLocation));
                					while ((read = sFileContent.read(bytes)) != -1) {
                						out.write(bytes, 0, read);
                					}
                					out.flush();
                	
                				} catch (IOException e) {
                					System.out.println(EXCEPTION_IN_VALIDATE_UPLOADED_PARTS_ZIP_FILE_ON_FILE_TRASFER + e.getMessage());
									res = Response.status(Response.Status.INTERNAL_SERVER_ERROR).entity(Collections.singletonMap(ERROR, e.getMessage())).type(MediaType.APPLICATION_JSON).build();
        							
                				} finally {
                					if (out != null) {
                						out.close();
                					}
                				}
                                paramMap.put(STD_ITEM_FILE, sFileLocation);  
                                paramMap.put(FILE_PATH, sFilePath);
                                paramMap.put(FILE_NAME, sFileName);
                        	}
                        }
                    }
                    
                    if(bFileNameNull && sFileName!=null && sTempFileName!=null) {
       	             
                    	sFileLocation = sFilePath + FORWARD_SLASH + sFileName;
						
						directory = new File(sFilePath);
						if (!directory.exists()) {
							directory.mkdir();
						}
						
						try {
                    		File fileTempExcel = new File(sFileLocationTemp); 
                    		File fileRenameExcel = new File(sFileLocation); 
                    		boolean flag = fileTempExcel.renameTo(fileRenameExcel); 
                    		if (flag == true) { 
                                System.out.println(FILE_SUCCESSFULLY_RENAMED); 
                            } 
                            else { 
                                System.out.println(FILE_RENAME_OPERATION_FAILED); 
                            }

                    	} catch (Exception e) {
                    		System.out.println(EXCEPTION_IN_VALIDATE_UPLOADED_PARTS_ZIP_FILE_ON_FILE_RENAME + e.getMessage());
							res = Response.status(Response.Status.INTERNAL_SERVER_ERROR).entity(Collections.singletonMap(ERROR, e.getMessage())).type(MediaType.APPLICATION_JSON).build();
                    	}
						paramMap.put(STD_ITEM_FILE, sFileLocation);  
						paramMap.put(FILE_PATH, sFilePath);
						paramMap.put(FILE_NAME, sFileName);
	              }
                        
                }
                
    			String strOutput = (String)service.validateUploadedPartsZipFile(context,paramMap); 
    			res = Response.ok(strOutput).type(MediaType.APPLICATION_JSON).build();
    			
			}
			
		}
		catch (Exception e)
		{
			System.out.println(EXCEPTION_IN_VALIDATE_UPLOADED_PARTS_ZIP + e.getMessage());
			res = Response.status(Response.Status.INTERNAL_SERVER_ERROR).entity(Collections.singletonMap(ERROR, e.getMessage())).type(MediaType.APPLICATION_JSON).build();
			
		}
		return res;
	}
	
	@GET
	@Path(GET_PARTS_DERIVED_OUTPUT_FILES)
	@Produces(MediaType.APPLICATION_JSON)
	public Response getPartsDerivedOutputFiles(@jakarta.ws.rs.core.Context HttpServletRequest request,
			 @DefaultValue(EMPTY) @QueryParam(ID) String strId,
			 @DefaultValue(EMPTY) @QueryParam(TIME_ZONE_PREF) String strtimeZonePref) throws Exception  {
		Response res = null;
		try
		{
			boolean isSCMandatory = false;
			matrix.db.Context context = getAuthenticatedContext(request, isSCMandatory);
			BOE_DigitalDataPackageExtractorService service = getDigitalDataPackageExtractorService(context);
			String strOutput = null;
			strOutput = (String)service.getPartsDerivedOutputFiles(context, strId,strtimeZonePref);
			res = Response.ok(strOutput).type(MediaType.APPLICATION_JSON).build();
		}
		catch (Exception e)
		{
			System.out.println(EXCEPTION_IN_GET_PARTS_DERIVED_OUTPUT_FILES + e.getMessage());
			res = Response.status(Response.Status.INTERNAL_SERVER_ERROR).entity(Collections.singletonMap(ERROR, e.getMessage())).type(MediaType.APPLICATION_JSON).build();
		}
		return res;
	}
	
	@GET
	@Path(GET_PACKAGE_ATTR_AND_MANIFEST_DERIVED_OUTPUT_ID)
	@Produces(MediaType.APPLICATION_JSON)
	public Response getPackageAttrAndManifestDerivedOutputId(@jakarta.ws.rs.core.Context HttpServletRequest request,
			 @DefaultValue(EMPTY) @QueryParam(ID) String strId) throws Exception  {
		Response res = null;
		try
		{
			boolean isSCMandatory = false;
			matrix.db.Context context = getAuthenticatedContext(request, isSCMandatory);
			BOE_DigitalDataPackageExtractorService service = getDigitalDataPackageExtractorService(context);
			String strOutput = null;
			strOutput = (String)service.getPackageAttrAndManifestDerivedOutputId(context, strId);
			res = Response.ok(strOutput).type(MediaType.APPLICATION_JSON).build();
		}
		catch (Exception e)
		{
			System.out.println(EXCEPTION_IN_GET_PACKAGE_ATTR_AND_MANIFEST_DERIVED_OUTPUT_ID + e.getMessage());
			res = Response.status(Response.Status.INTERNAL_SERVER_ERROR).entity(Collections.singletonMap(ERROR, e.getMessage())).type(MediaType.APPLICATION_JSON).build();
		}
		return res;
	}
	
	@GET
	@Path(GET_DDP_EXCHANGED_STATUS)
	@Produces(MediaType.APPLICATION_JSON)
	public Response getDDPExchangedStatus(@jakarta.ws.rs.core.Context HttpServletRequest request,
			@DefaultValue(EMPTY) @QueryParam(TIME_ZONE_PREF) String strtimeZonePref) throws Exception  {
		Response res = null;
		try
		{
			boolean isSCMandatory = false;
			matrix.db.Context context = getAuthenticatedContext(request, isSCMandatory);
			BOE_DigitalDataPackageExtractorService service = getDigitalDataPackageExtractorService(context);
			String strOutput = null;
			strOutput = (String)service.getDDPExchangedStatus(context,strtimeZonePref);
			res = Response.ok(strOutput).type(MediaType.APPLICATION_JSON).build();
		}
		catch (Exception e)
		{
			System.out.println(EXCEPTION_IN_GET_DDP_EXCHANGED_STATUS + e.getMessage());
			res = Response.status(Response.Status.INTERNAL_SERVER_ERROR).entity(Collections.singletonMap(ERROR, e.getMessage())).type(MediaType.APPLICATION_JSON).build();
		}
		return res;
	}
	
	@GET
	@Path(GET_IMPORTED_DDP_STATUS)
	@Produces(MediaType.APPLICATION_JSON)
	public Response getImportedDDPStatus(@jakarta.ws.rs.core.Context HttpServletRequest request,
			@DefaultValue(EMPTY) @QueryParam(TIME_ZONE_PREF) String strtimeZonePref) throws Exception  {
		Response res = null;
		try
		{
			boolean isSCMandatory = false;
			matrix.db.Context context = getAuthenticatedContext(request, isSCMandatory);
			BOE_DigitalDataPackageExtractorService service = getDigitalDataPackageExtractorService(context);
			String strOutput = null;
			strOutput = (String)service.getImportedDDPStatus(context,strtimeZonePref);
			res = Response.ok(strOutput).type(MediaType.APPLICATION_JSON).build();
		}
		catch (Exception e)
		{
			System.out.println(EXCEPTION_IN_GET_IMPORTED_DDP_STATUS + e.getMessage());
			res = Response.status(Response.Status.INTERNAL_SERVER_ERROR).entity(Collections.singletonMap(ERROR, e.getMessage())).type(MediaType.APPLICATION_JSON).build();
		}
		return res;
	}
	
	@GET
	@Path(GET_EXCHANGED_PARTS_STATUS)
	@Produces(MediaType.APPLICATION_JSON)
	public Response getExchangedPartsStatus(@jakarta.ws.rs.core.Context HttpServletRequest request) throws Exception  {
		Response res = null;
		try
		{
			boolean isSCMandatory = false;
			matrix.db.Context context = getAuthenticatedContext(request, isSCMandatory);
			BOE_DigitalDataPackageExtractorService service = getDigitalDataPackageExtractorService(context);
			String strOutput = null;
			strOutput = (String)service.getExchangedPartsStatus(context);
			res = Response.ok(strOutput).type(MediaType.APPLICATION_JSON).build();
		}
		catch (Exception e)
		{
			System.out.println(EXCEPTION_IN_GET_EXCHANGED_PARTS_STATUS + e.getMessage());
			res = Response.status(Response.Status.INTERNAL_SERVER_ERROR).entity(Collections.singletonMap(ERROR, e.getMessage())).type(MediaType.APPLICATION_JSON).build();
		}
		return res;
	}
	
	
	
	@GET
	@Path(GET_EXPANDED_PARTS_STATUS_WITH_IDS)
	@Produces(MediaType.APPLICATION_JSON)
	public Response getExpandedExchangedPartsStatusWithIds(@jakarta.ws.rs.core.Context HttpServletRequest request,
			@DefaultValue(EMPTY) @QueryParam(ID) String strId) throws Exception  {
		Response res = null;
		try
		{
			boolean isSCMandatory = false;
			matrix.db.Context context = getAuthenticatedContext(request, isSCMandatory);
			BOE_DigitalDataPackageExtractorService service = getDigitalDataPackageExtractorService(context);
			String strOutput = null;
			strOutput = (String)service.getExpandedExchangedPartsStatusWithIds(context,strId);
			res = Response.ok(strOutput).type(MediaType.APPLICATION_JSON).build();
		}
		catch (Exception e)
		{
			System.out.println(EXCEPTION_IN_GET_EXPANDED_PARTS_STATUS_WITH_IDS + e.getMessage());
			res = Response.status(Response.Status.INTERNAL_SERVER_ERROR).entity(Collections.singletonMap(ERROR, e.getMessage())).type(MediaType.APPLICATION_JSON).build();
		}
		return res;
	}
	
	@GET
	@Path(GET_EXCHANGED_PARTS_STATUS_WITH_IDS)
	@Produces(MediaType.APPLICATION_JSON)
	public Response getExchangedPartsStatusWithIds(@jakarta.ws.rs.core.Context HttpServletRequest request,
			@DefaultValue(EMPTY) @QueryParam(ID) String strId) throws Exception  {
		Response res = null;
		try
		{
			boolean isSCMandatory = false;
			matrix.db.Context context = getAuthenticatedContext(request, isSCMandatory);
			BOE_DigitalDataPackageExtractorService service = getDigitalDataPackageExtractorService(context);
			String strOutput = null;
			strOutput = (String)service.getExchangedPartsStatusWithIds(context,strId);
			res = Response.ok(strOutput).type(MediaType.APPLICATION_JSON).build();
		}
		catch (Exception e)
		{
			System.out.println(EXCEPTION_IN_GET_EXCHANGED_PARTS_STATUS_WITH_IDS + e.getMessage());
			res = Response.status(Response.Status.INTERNAL_SERVER_ERROR).entity(Collections.singletonMap(ERROR, e.getMessage())).type(MediaType.APPLICATION_JSON).build();
		}
		return res;
	}
	
	@POST
	@Path(GENERATE_PACKAGE_ATTR_AND_MANIFEST)
	@Produces(MediaType.APPLICATION_JSON)
	public Response downloadPartDerivedOutputFiles(@jakarta.ws.rs.core.Context HttpServletRequest request,String strPayload) throws Exception  {
		Response response = null;
		
		try
		{
			boolean isSCMandatory = false;
			matrix.db.Context context = getAuthenticatedContext(request, isSCMandatory);
			BOE_DigitalDataPackageExtractorService service = getDigitalDataPackageExtractorService(context);
			Map<String, String> mpParamMAP = new HashMap<String, String>();
			String sFilePath = context.createWorkspace();
			JsonReader jsonReader = Json.createReader(new StringReader(strPayload));
			JsonObject jsonObject = jsonReader.readObject(); 
			String strOutput = null;
			String strId = (String)jsonObject.getString(OBJECTID);
			String strName = (String)jsonObject.getString(NAME);
			if(UIUtil.isNotNullAndNotEmpty(strId)) {
				mpParamMAP.put(ID, strId);
				mpParamMAP.put(NAME, strName);
				mpParamMAP.put(FILE_PATH, sFilePath);
				strOutput = (String)service.generatePackageAttrAndManifest(context,mpParamMAP);
				response = Response.ok(strOutput).type(MediaType.APPLICATION_JSON).build();
			}
			else {
				response = Response.status(Response.Status.BAD_REQUEST).entity(MISSING_REQUIRED_FIELD_OBJECTID).type(MediaType.TEXT_PLAIN).build();
			}
			
		}
		catch (Exception e)
		{
			e.printStackTrace();
			System.out.println(EXCEPTION_IN_GENERATE_PACKAGE_ATTR_AND_MANIFEST + e.getMessage());
			response = Response.status(Response.Status.INTERNAL_SERVER_ERROR).entity(Collections.singletonMap(ERROR, e.getMessage())).type(MediaType.APPLICATION_JSON).build();
		}
		return response;
	}
	
	@POST
	@Path(SET_INTERFACE_ON_PACKAGE_OR_PUBLICATION)
	@Produces(MediaType.APPLICATION_JSON)
	public Response setInterfaceOnPackageOrPublication(@jakarta.ws.rs.core.Context HttpServletRequest request,String strPayload) throws Exception  {
		Response response = null;
		
		try
		{
			boolean isSCMandatory = false;
			matrix.db.Context context = getAuthenticatedContext(request, isSCMandatory);
			BOE_DigitalDataPackageExtractorService service = getDigitalDataPackageExtractorService(context);
			Map<String, String> mpParamMAP = new HashMap<String, String>();
			String sFilePath = context.createWorkspace();
			JsonReader jsonReader = Json.createReader(new StringReader(strPayload));
			JsonObject jsonObject = jsonReader.readObject(); 
			String strOutput = null;
			String strId = (String)jsonObject.getString(OBJECTID);
			String strName = (String)jsonObject.getString(NAME);
			String strProject = (String)jsonObject.getString(PROJECT);
			if(UIUtil.isNotNullAndNotEmpty(strId)) {
				mpParamMAP.put(ID, strId);
				mpParamMAP.put(NAME, strName);
				mpParamMAP.put(PROJECT, strProject);
				strOutput = (String)service.setInterfaceOnPackageOrPublication(context,mpParamMAP);
				response = Response.ok(strOutput).type(MediaType.APPLICATION_JSON).build();
			}
			else {
				response = Response.status(Response.Status.BAD_REQUEST).entity(MISSING_REQUIRED_FIELD_OBJECTID).type(MediaType.TEXT_PLAIN).build();
			}
			
		}
		catch (Exception e)
		{
			System.out.println(EXCEPTION_IN_SET_INTERFACE_ON_PACKAGE_OR_PUBLICATION + e.getMessage());
			response = Response.status(Response.Status.INTERNAL_SERVER_ERROR).entity(Collections.singletonMap(ERROR, e.getMessage())).type(MediaType.APPLICATION_JSON).build();
		}
		return response;
	}
	
	@POST
	@Path(CKECK_IN_FILE)
	@Produces(MediaType.APPLICATION_JSON)
	@Consumes(MediaType.MULTIPART_FORM_DATA)
	public Response checkInFile(@jakarta.ws.rs.core.Context HttpServletRequest request) throws Exception  {
		Response res = null;
		FileOutputStream out = null;
		boolean bFileNameNull = false;
		File directory = null;
		try
		{
			if (ServletFileUpload.isMultipartContent(request)) {
				FileItemFactory factory = new DiskFileItemFactory();
	            ServletFileUpload fileUpload = new ServletFileUpload(factory);
	            
				boolean isSCMandatory = false;
				matrix.db.Context context = getAuthenticatedContext(request, isSCMandatory);
				BOE_DigitalDataPackageExtractorService service = getDigitalDataPackageExtractorService(context);
				String sFilePath = context.createWorkspace();
				String sFileLocation = null;
				String sFileLocationTemp = null;
				InputStream sFileContent = null;
    			String sFileName = null;
    			String sTempFileName = null;
    			int read = 0;
    			byte[] bytes = null;
    			
    			Map<String,String> paramMap = new HashMap<String,String>();
    			paramMap.put(FILE_PATH, sFilePath);
    			List<FileItem> items = fileUpload.parseRequest(request);
                if (items != null) {
                    Iterator<FileItem> iter = items.iterator();
                    FileItem fItem = null;
                    String sFieldName = null;
                    String sFieldValue = null;
                    /*
                     * Return true if the instance represents a simple form
                     * field. Return false if it represents an uploaded file.
                     */
                    while (iter.hasNext()) {
                    	fItem = iter.next();
                        sFieldName = fItem.getFieldName();
                        sFieldValue = fItem.getString();
                        if (fItem.isFormField()) {
                        	if (sFieldName.equals(FILE_NAME))
                            {
                            	sFileName = sFieldValue;
                            	
                            } else {
                            	paramMap.put(sFieldName, sFieldValue);
                            	
                            }
                            
                        } else {
                        	
                        	sFileContent = fItem.getInputStream();
                        	if(sFileName==null || sFileName.equals(EMPTY)) {
	                        	bFileNameNull = true;
	                        	sTempFileName = TEMP_FILE_NAME;
	                        	
	                        	sFileLocationTemp = sFilePath + FORWARD_SLASH + sTempFileName;
	                        	
	                        	directory = new File(sFilePath);
	                        	if (!directory.exists()) {
	                        		directory.mkdir();
	                        	}
                            	
                                try {
                					read = 0;
                					bytes = new byte[BUFFER_SIZE];
                	
                					out = new FileOutputStream(new File(sFileLocationTemp));
                					while ((read = sFileContent.read(bytes)) != -1) {
                						out.write(bytes, 0, read);
                					}
                					out.flush();
                	
                				} catch (IOException e) {
                					System.out.println(EXCEPTION_IN_CKECK_IN_FILE_ON_FILE_TRASFER + e.getMessage());
                					res = Response.status(Response.Status.INTERNAL_SERVER_ERROR).entity(Collections.singletonMap(ERROR, e.getMessage())).type(MediaType.APPLICATION_JSON).build();
                				} finally {
                					if (out != null) {
                						out.close();
                					}
                				}
                                paramMap.put(STD_ITEM_FILE, sFileLocationTemp);  
                                paramMap.put(FILE_PATH, sFilePath);
                                paramMap.put(FILE_NAME, sFileName);
	                        	
                        	} else {
                        		sFileLocation = sFilePath + FORWARD_SLASH + sFileName;
                            	
                                try {
                					read = 0;
                					bytes = new byte[BUFFER_SIZE];
                	
                					out = new FileOutputStream(new File(sFileLocation));
                					while ((read = sFileContent.read(bytes)) != -1) {
                						out.write(bytes, 0, read);
                					}
                					out.flush();
                	
                				} catch (IOException e) {
                					System.out.println(EXCEPTION_IN_CKECK_IN_FILE_ON_FILE_TRASFER + e.getMessage());
                					res = Response.status(Response.Status.INTERNAL_SERVER_ERROR).entity(Collections.singletonMap(ERROR, e.getMessage())).type(MediaType.APPLICATION_JSON).build();
        							
                				} finally {
                					if (out != null) {
                						out.close();
                					}
                				}
                                paramMap.put(STD_ITEM_FILE, sFileLocation);  
                                paramMap.put(FILE_PATH, sFilePath);
                                paramMap.put(FILE_NAME, sFileName);
                        	}
                        }
                    }
                    
                    if(bFileNameNull && sFileName!=null && sTempFileName!=null) {
       	             
                    	sFileLocation = sFilePath + FORWARD_SLASH + sFileName;
						
						directory = new File(sFilePath);
						if (!directory.exists()) {
							directory.mkdir();
						}
						
						try {
                    		File fileTempExcel = new File(sFileLocationTemp); 
                    		File fileRenameExcel = new File(sFileLocation); 
                    		boolean flag = fileTempExcel.renameTo(fileRenameExcel); 
                    		if (flag == true) { 
                                System.out.println(FILE_SUCCESSFULLY_RENAMED); 
                            } 
                            else { 
                                System.out.println(FILE_RENAME_OPERATION_FAILED); 
                            }

                    	} catch (Exception e) {
                    		System.out.println(EXCEPTION_IN_CKECK_IN_FILE_ON_FILE_RENAME + e.getMessage());
                    		res = Response.status(Response.Status.INTERNAL_SERVER_ERROR).entity(Collections.singletonMap(ERROR, e.getMessage())).type(MediaType.APPLICATION_JSON).build();
                    	}
						paramMap.put(STD_ITEM_FILE, sFileLocation);  
						paramMap.put(FILE_PATH, sFilePath);
						paramMap.put(FILE_NAME, sFileName);
	              }
                        
                }
                
    			String strOutput = (String)service.checkInFile(context,paramMap); 
				
				// Wrap in try-with-resources to automatically close the JsonReader
				try (JsonReader reader = Json.createReader(new StringReader(strOutput))) {
					
					// 1. Convert the string to a Jakarta JsonObject
					JsonObject jsonOutput = reader.readObject();
					
					// 2. Define the target key you want to validate
					String targetKey = ERROR; 
					
					// 3. Check if key is present
					if (jsonOutput.containsKey(targetKey)) {
						JsonValue value = jsonOutput.get(targetKey);
						
						// Check if the value is not JSON null and its text content is not empty
						if (value != JsonValue.NULL && !jsonOutput.getString(targetKey).trim().isEmpty()) {
							
							// Update response with 400 Bad Request if error key is present and valid
							res = Response.status(Response.Status.BAD_REQUEST).entity(strOutput).type(MediaType.APPLICATION_JSON).build();
							
						}
					} else {
						// Normal successful response if key is missing, null, or empty
						res = Response.ok(strOutput).type(MediaType.APPLICATION_JSON).build();
					}

				} catch (Exception e) {
					// Handle parsing errors if strOutput is not valid JSON
					res = Response.status(Response.Status.INTERNAL_SERVER_ERROR).entity(Collections.singletonMap(ERROR, e.getMessage())).type(MediaType.APPLICATION_JSON).build();
				}
    			
			}
			
		}
		catch (Exception e)
		{
			System.out.println(EXCEPTION_IN_CKECK_IN_FILE + e.getMessage());
			res = Response.status(Response.Status.INTERNAL_SERVER_ERROR).entity(Collections.singletonMap(ERROR, e.getMessage())).type(MediaType.APPLICATION_JSON).build();
			
		}
		return res;
	}
	
	@POST
	@Path(EXPORT_DDP_ZIP_FILE)
	@Produces(MediaType.APPLICATION_JSON)
	public Response exportDDPZipFile(@jakarta.ws.rs.core.Context HttpServletRequest request,String strPayload) throws Exception  {
		Response response = null;
		
		try
		{
			boolean isSCMandatory = false;
			matrix.db.Context context = getAuthenticatedContext(request, isSCMandatory);
			BOE_DigitalDataPackageExtractorService service = getDigitalDataPackageExtractorService(context);
			String sFilePath = context.createWorkspace();
			JsonReader jsonReader = Json.createReader(new StringReader(strPayload));
			JsonObject jsonObject = jsonReader.readObject(); 
			String strOutput = null;
			String strId = (String)jsonObject.getString(OBJECTID);
			String strName = (String)jsonObject.getString(NAME);
			String strTimeZonePref = (String)jsonObject.getString(TIME_ZONE_PREF);
			if(UIUtil.isNotNullAndNotEmpty(strId)) {
				strOutput = (String)service.exportDDPZipFile(context,strId,strName,strTimeZonePref);
				response = Response.ok(strOutput).type(MediaType.APPLICATION_JSON).build();
			}
			
		}
		catch (Exception e)
		{
			System.out.println(EXCEPTION_IN_EXPORT_DDP_ZIP_FILE + e.getMessage());
			response = Response.status(Response.Status.INTERNAL_SERVER_ERROR).entity(Collections.singletonMap(ERROR, e.getMessage())).type(MediaType.APPLICATION_JSON).build();
		}
		return response;
	}
	
	@POST
	@Path(CREATE_DDP_IMPORT_REQUESTED_DATA)
	@Produces(MediaType.APPLICATION_JSON)
	@Consumes(MediaType.MULTIPART_FORM_DATA)
	/**
	 * @return response in JSON format
	 * @throws Exception  when operation fails
	 */
	public Response createDDPImportRequestedData(@jakarta.ws.rs.core.Context HttpServletRequest request) {

		Response res = null;
		FileOutputStream out = null;
		boolean bFileNameNull = false;
		File directory = null;
		try
		{
			if (ServletFileUpload.isMultipartContent(request)) {
				FileItemFactory factory = new DiskFileItemFactory();
	            ServletFileUpload fileUpload = new ServletFileUpload(factory);
	            
				boolean isSCMandatory = false;
				matrix.db.Context context = getAuthenticatedContext(request, isSCMandatory);
				BOE_DigitalDataPackageExtractorService service = getDigitalDataPackageExtractorService(context);
				String sFilePath = context.createWorkspace();
				String sFileLocation = null;
				String sFileLocationTemp = null;
				InputStream sFileContent = null;
    			String sFileName = null;
    			String sTempFileName = null;
    			int read = 0;
    			byte[] bytes = null;
    			
    			Map<String,String> paramMap = new HashMap<String,String>();
    			paramMap.put(FILE_PATH, sFilePath);
    			List<FileItem> items = fileUpload.parseRequest(request);
                if (items != null) {
                    Iterator<FileItem> iter = items.iterator();
                    FileItem fItem = null;
                    String sFieldName = null;
                    String sFieldValue = null;
                    /*
                     * Return true if the instance represents a simple form
                     * field. Return false if it represents an uploaded file.
                     */
                    while (iter.hasNext()) {
                    	fItem = iter.next();
                        sFieldName = fItem.getFieldName();
                        sFieldValue = fItem.getString();
                        if (fItem.isFormField()) {
                        	if (sFieldName.equals(STD_ITEM_FILE_NAME))
                            {
                            	sFileName = sFieldValue;
                            	
                            } else {
                            	paramMap.put(sFieldName, sFieldValue);
                            	
                            }
                            
                        } else {
                        	
                        	sFileContent = fItem.getInputStream();
                        	if(sFileName==null || sFileName.equals(EMPTY)) {
	                        	bFileNameNull = true;
	                        	sTempFileName = TEMP_FILE_NAME;
	                        	
	                        	sFileLocationTemp = sFilePath + FORWARD_SLASH + sTempFileName;
	                        	
	                        	directory = new File(sFilePath);
	                        	if (!directory.exists()) {
	                        		directory.mkdir();
	                        	}
                            	
                                try {
                					read = 0;
                					bytes = new byte[BUFFER_SIZE];
                	
                					out = new FileOutputStream(new File(sFileLocationTemp));
                					while ((read = sFileContent.read(bytes)) != -1) {
                						out.write(bytes, 0, read);
                					}
                					out.flush();
                	
                				} catch (IOException e) {
                					System.out.println(EXCEPTION_IN_CREATE_DDP_IMPORT_REQUESTED_DATA_ON_FILE_TRASFER + e.getMessage());
									res = Response.status(Response.Status.INTERNAL_SERVER_ERROR).entity(Collections.singletonMap(ERROR, e.getMessage())).type(MediaType.APPLICATION_JSON).build();
                				} finally {
                					if (out != null) {
                						out.close();
                					}
                				}
                                paramMap.put(STD_ITEM_FILE, sFileLocationTemp);  
                                paramMap.put(FILE_PATH, sFilePath);
                                paramMap.put(FILE_NAME, sFileName);
	                        	
                        	} else {
                        		sFileLocation = sFilePath + FORWARD_SLASH + sFileName;
                            	
                                try {
                					read = 0;
                					bytes = new byte[BUFFER_SIZE];
                	
                					out = new FileOutputStream(new File(sFileLocation));
                					while ((read = sFileContent.read(bytes)) != -1) {
                						out.write(bytes, 0, read);
                					}
                					out.flush();
                	
                				} catch (IOException e) {
                					System.out.println(EXCEPTION_IN_CREATE_DDP_IMPORT_REQUESTED_DATA_ON_FILE_TRASFER + e.getMessage());
									res = Response.status(Response.Status.INTERNAL_SERVER_ERROR).entity(Collections.singletonMap(ERROR, e.getMessage())).type(MediaType.APPLICATION_JSON).build();
        							
                				} finally {
                					if (out != null) {
                						out.close();
                					}
                				}
                                paramMap.put(STD_ITEM_FILE, sFileLocation);  
                                paramMap.put(FILE_PATH, sFilePath);
                                paramMap.put(FILE_NAME, sFileName);
                        	}
                        }
                    }
                    
                    if(bFileNameNull && sFileName!=null && sTempFileName!=null) {
       	             
                    	sFileLocation = sFilePath + FORWARD_SLASH + sFileName;
						
						directory = new File(sFilePath);
						if (!directory.exists()) {
							directory.mkdir();
						}
						
						try {
                    		File fileTempExcel = new File(sFileLocationTemp); 
                    		File fileRenameExcel = new File(sFileLocation); 
                    		boolean flag = fileTempExcel.renameTo(fileRenameExcel); 
                    		if (flag == true) { 
                                System.out.println(FILE_SUCCESSFULLY_RENAMED); 
                            } 
                            else { 
                                System.out.println(FILE_RENAME_OPERATION_FAILED); 
                            }

                    	} catch (Exception e) {
                    		System.out.println(EXCEPTION_IN_CREATE_DDP_IMPORT_REQUESTED_DATA_ON_FILE_RENAME + e.getMessage());
							res = Response.status(Response.Status.INTERNAL_SERVER_ERROR).entity(Collections.singletonMap(ERROR, e.getMessage())).type(MediaType.APPLICATION_JSON).build();
                    	}
						paramMap.put(STD_ITEM_FILE, sFileLocation);  
						paramMap.put(FILE_PATH, sFilePath);
						paramMap.put(FILE_NAME, sFileName);
	              }
                        
                }
                
    			String strOutput = (String)service.createDDPImportRequestedData(context,paramMap); 
    			res = Response.ok(strOutput).type(MediaType.APPLICATION_JSON).build();
    			
			}
			
		}
		catch (Exception e)
		{
			System.out.println(EXCEPTION_IN_CREATE_DDP_IMPORT_REQUESTED_DATA + e.getMessage());
			res = Response.status(Response.Status.INTERNAL_SERVER_ERROR).entity(Collections.singletonMap(ERROR, e.getMessage())).type(MediaType.APPLICATION_JSON).build();
			
		}
		return res;
	
	}
}