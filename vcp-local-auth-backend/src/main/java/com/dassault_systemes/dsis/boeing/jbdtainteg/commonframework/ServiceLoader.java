package com.dassault_systemes.dsis.boeing.jbdtainteg.commonframework;

import java.io.BufferedReader;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.URL;
import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.LinkedHashSet;
import java.util.List;

public class ServiceLoader<T> {
	private static final Charset UTF8 = Charset.forName("UTF-8");

    private final ClassLoader _loader;


    public ServiceLoader(ClassLoader iLoader) {
    	if(null != iLoader)
    		_loader = iLoader;
    	else
    		_loader = ClassLoader.getSystemClassLoader();
    }

    /**
     * Load the providers for a service type.
     *
     * @param serviceType the type of service to load
     * @return an unmodifiable collection of service providers
     * @throws IOException if there was a problem loading any service
     */
    public List<T> load(Class<T> serviceType) throws IOException {
        String configFile = serviceType.getName();

        LinkedHashSet<String> containerServicesFound = new LinkedHashSet<String>();


        Enumeration<URL> resources;
        if (_loader == null) {
            resources = ClassLoader.getSystemResources(configFile);
        } else {
            resources = _loader.getResources(configFile);
        }
        
        while (resources.hasMoreElements()) {
            parseConfigFile(containerServicesFound, resources.nextElement());
        }

        // load the discovered services
        if (containerServicesFound.isEmpty()) {
            return Collections.emptyList();
        }
        return loadServices(serviceType, containerServicesFound);
    }

    private void parseConfigFile(LinkedHashSet<String> servicesFound, URL url)
            throws IOException {
        InputStream is = null;
        try {
        	is= new FileInputStream(url.getFile());
            InputStreamReader in = new InputStreamReader(is, UTF8);
			BufferedReader reader = new BufferedReader(in);
            String line;
            while ((line = reader.readLine()) != null) {
                int i = line.indexOf('#');
                if (i >= 0) {
                    line = line.substring(0, i);
                }
                line = line.trim();
                if (line.length() == 0) {
                    continue;
                }
                servicesFound.add(line);
            }
            reader.close();
        } finally {
            if (is != null) {
                is.close();
            }
        }
    }

    private List<T> loadServices(Class<T> serviceType, LinkedHashSet<String> servicesFound)throws IOException {
        List<T> services = new ArrayList<T>(servicesFound.size());
        for (String serviceClass : servicesFound) {
            try {

                Class<?> clazz = Class.forName(serviceClass.trim());
                services.add(serviceType.cast(clazz.newInstance()));
            } catch (ClassNotFoundException e) {
                throw new IOException(e);
            } catch (InstantiationException e) {
                throw new IOException(e);
            } catch (IllegalAccessException e) {
                throw new IOException(e);
            } catch (ClassCastException e) {
                throw new IOException(e);
            }
        }
        return Collections.unmodifiableList(services);
    }
}
