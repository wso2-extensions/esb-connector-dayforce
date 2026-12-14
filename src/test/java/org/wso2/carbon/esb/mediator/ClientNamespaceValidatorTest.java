/*
 * Copyright (c) 2026, WSO2 LLC. (https://www.wso2.com).
 *
 * WSO2 LLC. licenses this file to you under the Apache License,
 * Version 2.0 (the "License"); you may not use this file except
 * in compliance with the License.
 * You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing,
 * software distributed under the License is distributed on an
 * "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
 * KIND, either express or implied. See the License for the
 * specific language governing permissions and limitations
 * under the License.
 */
package org.wso2.carbon.esb.mediator;

import org.apache.synapse.MessageContext;
import org.apache.synapse.SynapseException;
import org.apache.synapse.config.SynapseConfiguration;
import org.apache.synapse.core.axis2.Axis2MessageContext;
import org.testng.Assert;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

public class ClientNamespaceValidatorTest {

    private static final String CLIENT_NAMESPACE = "uri.var.clientNamespace";
    private static final String URI_PATH = "uri.var.uriPath";
    private static final String REGISTRY_PATH = "uri.var.registryPath";

    @DataProvider(name = "registryPaths")
    public Object[][] registryPaths() {
        return new Object[][]{
                // uriPath, clientNamespace, expected registry path
                {"connectors/Dayforce/", "usconfigr57.dayforcehcm.com/Api/ddn",
                        "connectors/Dayforce/usconfigr57.dayforcehcm.com/Api/ddn"},
                {"connectors/Dayforce", "usconfigr57.dayforcehcm.com/Api/ddn",
                        "connectors/Dayforce/usconfigr57.dayforcehcm.com/Api/ddn"},
                {"connectors/Dayforce/", "/usconfigr57.dayforcehcm.com/Api/ddn",
                        "connectors/Dayforce/usconfigr57.dayforcehcm.com/Api/ddn"},
                {"connectors/Dayforce", "/usconfigr57.dayforcehcm.com/Api/ddn",
                        "connectors/Dayforce/usconfigr57.dayforcehcm.com/Api/ddn"},
                {"connectors/Dayforce/", "//usconfigr57.dayforcehcm.com/Api/ddn",
                        "connectors/Dayforce/usconfigr57.dayforcehcm.com/Api/ddn"},
                {"connectors/Dayforce/", "usconfigr57.dayforcehcm.com/Api/ddn/",
                        "connectors/Dayforce/usconfigr57.dayforcehcm.com/Api/ddn/"},
                {"conf:connectors/Dayforce/", "usconfigr57.dayforcehcm.com/Api/ddn",
                        "conf:connectors/Dayforce/usconfigr57.dayforcehcm.com/Api/ddn"}
        };
    }

    @DataProvider(name = "underUriPath")
    public Object[][] underUriPath() {
        return new Object[][]{
                {"usconfigr57.dayforcehcm.com/Api/ddn"},
                {"/usconfigr57.dayforcehcm.com/Api/ddn"},
                {"usconfigr57.dayforcehcm.com/Api/acme.corp"},
                {"usconfigr57.dayforcehcm.com:8443/Api/ddn"},
                {"usconfigr57.dayforcehcm.com/Api/ddn/"},
                {"usconfigr57.dayforcehcm.com"},
                // Dot segments, empty segments and percent-encoding that still stay under uriPath.
                {"usconfigr57.dayforcehcm.com/Api/./ddn"},
                {"usconfigr57.dayforcehcm.com//Api/ddn"},
                {"usconfigr57.dayforcehcm.com/Api/../Api/ddn"},
                {"usconfigr57.dayforcehcm.com/Api/%64dn"},
                {"usconfigr57.dayforcehcm.com/Api/%2e%2e/ddn"}
        };
    }

    @DataProvider(name = "withAt")
    public Object[][] withAt() {
        return new Object[][]{
                {"@"},
                {"user@usconfigr57.dayforcehcm.com/Api/ddn"},
                {"usconfigr57.dayforcehcm.com/Api/ddn@x"},
                {"usconfigr57.dayforcehcm.com/Api/ddn@"}
        };
    }

    @DataProvider(name = "outsideUriPath")
    public Object[][] outsideUriPath() {
        return new Object[][]{
                // Above uriPath.
                {"../conf"},
                {"usconfigr57.dayforcehcm.com/Api/../../../conf"},
                {"usconfigr57.dayforcehcm.com/Api/%2e%2e/%2e%2e/%2e%2e/conf"},
                {"usconfigr57.dayforcehcm.com/Api/%2E%2E/%2E%2E/%2E%2E/conf"},
                {"usconfigr57.dayforcehcm.com%2f..%2f..%2fconf"},
                // On uriPath itself.
                {""},
                {"."},
                {"/"},
                {"usconfigr57.dayforcehcm.com/.."},
                // Not a path the registry can resolve.
                {"usconfigr57.dayforcehcm.com\\..\\..\\conf"}
        };
    }

    @Test(dataProvider = "registryPaths")
    public void joinsUriPathAndClientNamespaceWithOneSeparator(String uriPath, String clientNamespace,
                                                               String expected) {
        MessageContext synCtx = messageContext(uriPath, clientNamespace);

        Assert.assertTrue(new ClientNamespaceValidator().mediate(synCtx));
        Assert.assertEquals(synCtx.getProperty(REGISTRY_PATH), expected);
        Assert.assertEquals(synCtx.getProperty(CLIENT_NAMESPACE), clientNamespace);
    }

    @Test(dataProvider = "underUriPath")
    public void acceptsPathsUnderUriPath(String clientNamespace) {
        MessageContext synCtx = messageContext(clientNamespace);

        Assert.assertTrue(new ClientNamespaceValidator().mediate(synCtx));
        Assert.assertEquals(synCtx.getProperty(CLIENT_NAMESPACE), clientNamespace);
        Assert.assertNotNull(synCtx.getProperty(REGISTRY_PATH));
    }

    @Test(dataProvider = "withAt")
    public void rejectsAt(String clientNamespace) {
        assertRejected(messageContext(clientNamespace));
    }

    @Test(dataProvider = "outsideUriPath")
    public void rejectsPathsOutsideUriPath(String clientNamespace) {
        assertRejected(messageContext(clientNamespace));
    }

    @Test
    public void rejectsMissingClientNamespace() {
        assertRejected(messageContext(null));
    }

    private static void assertRejected(MessageContext synCtx) {
        try {
            new ClientNamespaceValidator().mediate(synCtx);
            Assert.fail("Expected a fault for clientNamespace: " + synCtx.getProperty(CLIENT_NAMESPACE));
        } catch (SynapseException e) {
            Assert.assertTrue(e.getMessage().startsWith("Invalid clientNamespace"), e.getMessage());
        }
        Assert.assertNull(synCtx.getProperty(REGISTRY_PATH));
    }

    private static MessageContext messageContext(String clientNamespace) {
        return messageContext("connectors/Dayforce/", clientNamespace);
    }

    private static MessageContext messageContext(String uriPath, String clientNamespace) {
        MessageContext synCtx = new Axis2MessageContext(
                new org.apache.axis2.context.MessageContext(), new SynapseConfiguration(), null);
        synCtx.setProperty(URI_PATH, uriPath);
        if (clientNamespace != null) {
            synCtx.setProperty(CLIENT_NAMESPACE, clientNamespace);
        }
        return synCtx;
    }
}
