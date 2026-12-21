export JAVA_HOME=/opt/ds/java/default/jre/bin/java
export CPIMS_FOLDER=/home/3dx/cpims_code/
export CLASSPATH=.:dsis_cpims_integration_webclient.jar:lib/*
cd $CPIMS_FOLDER
"$JAVA_HOME" -cp "$CLASSPATH" dsis.cpims.integration.webclient.MainClass http_input.in.properties
