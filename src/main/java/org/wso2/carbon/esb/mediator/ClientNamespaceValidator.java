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
import org.apache.synapse.mediators.AbstractMediator;

import java.io.File;
import java.net.URI;

/** Validates clientNamespace and sets uri.var.registryPath, the registry path it maps to under uriPath. */
public class ClientNamespaceValidator extends AbstractMediator {

    @Override
    public boolean mediate(MessageContext synCtx) {
        Object clientNamespace = synCtx.getProperty("uri.var.clientNamespace");
        if (clientNamespace == null || clientNamespace.toString().contains("@")
                || !staysUnderUriPath(clientNamespace.toString())) {
            handleException("Invalid clientNamespace: it must not contain '@' and must resolve to a path "
                    + "under uriPath", synCtx);
        } else {
            synCtx.setProperty("uri.var.registryPath",
                    registryPath(synCtx.getProperty("uri.var.uriPath"), clientNamespace.toString()));
        }
        return true;
    }

    // Joins uriPath and clientNamespace with exactly one '/' between them.
    static String registryPath(Object uriPath, String clientNamespace) {
        String base = uriPath == null ? "" : uriPath.toString();
        if (!base.isEmpty() && !base.endsWith("/")) {
            base = base + "/";
        }
        return base + clientNamespace.replaceFirst("^/+", "");
    }

    private static boolean staysUnderUriPath(String clientNamespace) {
        try {
            // Decodes the value once, as the registry does, and resolves it under a placeholder base.
            URI base = new File(URI.create("file:///base/")).toURI();
            URI path = new File(URI.create("file:///base/" + clientNamespace)).toURI().normalize();
            URI relative = base.relativize(path);
            return !relative.isAbsolute() && !relative.getPath().isEmpty();
        } catch (IllegalArgumentException e) {
            return false;
        }
    }
}
