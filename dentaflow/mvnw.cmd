@REM ----------------------------------------------------------------------------
@REM Licensed to the Apache Software Foundation (ASF) under one
@REM or more contributor license agreements.  See the NOTICE file
@REM distributed with this work for additional information
@REM regarding copyright ownership.  The ASF licenses this file
@REM to you under the Apache License, Version 2.0 (the
@REM "License"); you may not use this file except in compliance
@REM with the License.  You may obtain a copy of the License at
@REM
@REM    https://www.apache.org/licenses/LICENSE-2.0
@REM
@REM Unless required by applicable law or agreed to in writing,
@REM software distributed under the License is distributed on an
@REM "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
@REM KIND, either express or implied.  See the License for the
@REM specific language governing permissions and limitations
@REM under the License.
@REM ----------------------------------------------------------------------------

@REM Begin all REM://DIFFONLY lines are ignored when comparing
@REM Maven Wrapper script for Windows

@IF "%__MVNW_ARG0__%"=="" SET __MVNW_ARG0__=%~dpnx0
@SET __MVNW_PSMODULEP_SAVE=%PSModulePath%
@SET PSModulePath=
@FOR /F "usebackq tokens=1* delims==" %%A IN (`powershell -noprofile "& {[Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12; $distributionUrl = (Get-Content -Raw '%~dp0.mvn\wrapper\maven-wrapper.properties' | Select-String -Pattern 'distributionUrl=(.*)').Matches.Groups[1].Value.Trim(); $wrapperUrl = (Get-Content -Raw '%~dp0.mvn\wrapper\maven-wrapper.properties' | Select-String -Pattern 'wrapperUrl=(.*)').Matches.Groups[1].Value.Trim(); $wrapperJar = '%~dp0.mvn\wrapper\maven-wrapper.jar'; if (-not (Test-Path $wrapperJar)) { Invoke-WebRequest -Uri $wrapperUrl -OutFile $wrapperJar }; Write-Output \"JAVA_EXE=$((Get-Command java -ErrorAction SilentlyContinue).Source)\"; Write-Output \"DIST_URL=$distributionUrl\"}"`) DO @SET "%%A=%%B"
@SET PSModulePath=%__MVNW_PSMODULEP_SAVE%

@SET WRAPPER_JAR="%~dp0.mvn\wrapper\maven-wrapper.jar"

@REM Find java.exe
@IF NOT "%JAVA_HOME%"=="" (
    @SET "JAVA_EXE=%JAVA_HOME%\bin\java.exe"
) ELSE (
    @SET "JAVA_EXE=java.exe"
)

@REM Verify java
@"%JAVA_EXE%" -version >NUL 2>&1
@IF %ERRORLEVEL% NEQ 0 (
    @ECHO Error: JAVA_HOME is not set and no 'java' command could be found in your PATH. 1>&2
    @ECHO Please set the JAVA_HOME variable in your environment to match the location of your Java installation. 1>&2
    @EXIT /B 1
)

@REM Download wrapper jar if needed
@IF NOT EXIST %WRAPPER_JAR% (
    @ECHO Downloading Maven Wrapper...
    @powershell -noprofile -Command "[Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12; Invoke-WebRequest -Uri 'https://repo.maven.apache.org/maven2/org/apache/maven/wrapper/maven-wrapper/3.3.2/maven-wrapper-3.3.2.jar' -OutFile '%~dp0.mvn\wrapper\maven-wrapper.jar'"
)

@"%JAVA_EXE%" ^
  -Dmaven.multiModuleProjectDirectory="%~dp0" ^
  %MAVEN_OPTS% ^
  -jar %WRAPPER_JAR% %*

@IF %ERRORLEVEL% NEQ 0 EXIT /B %ERRORLEVEL%
