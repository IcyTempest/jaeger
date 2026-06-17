package com.dib.tracing;

//import io.opentelemetry.contrib.attach.core.CoreRuntimeAttach;
//
//import java.nio.file.Paths;
//
//public final class RuntimeAttach {
//    public static void attachJavaagentToCurrentJvm() {
//        String agentPath = Paths.get("build", "agents", "opentelemetry-javaagent.jar")
//                .toAbsolutePath()
//                .toString();
//
//        System.out.println("agentPath: " + agentPath);
//        CoreRuntimeAttach distroRuntimeAttach = new CoreRuntimeAttach(agentPath);
//        distroRuntimeAttach.attachJavaagentToCurrentJvm();
//    }
//
//    private RuntimeAttach() {
//    }
//}
