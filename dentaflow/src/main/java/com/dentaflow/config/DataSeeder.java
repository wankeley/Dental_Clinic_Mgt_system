package com.dentaflow.config;


import com.dentaflow.domain.user.Permission;
import com.dentaflow.domain.user.Role;
import com.dentaflow.domain.user.User;

import com.dentaflow.repository.PermissionRepository;
import com.dentaflow.repository.RoleRepository;
import com.dentaflow.repository.ResourceRepository;
import com.dentaflow.repository.SystemEventRepository;
import com.dentaflow.repository.UserRepository;
import com.dentaflow.domain.resource.Resource;
import com.dentaflow.domain.appointment.SystemEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.time.LocalDateTime;

/**
 * Seeds default roles, permissions, and the super admin user on application startup.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class DataSeeder implements CommandLineRunner {

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final PermissionRepository permissionRepository;
    private final PasswordEncoder passwordEncoder;

    private final ResourceRepository resourceRepository;
    private final SystemEventRepository systemEventRepository;

    @Override
    @Transactional
    public void run(String... args) {
        // Check if initial seeding is needed
        if (roleRepository.count() == 0 && userRepository.count() == 0) {
            log.info("Seeding initial data...");
            List<Permission> allPermissions = seedPermissions();
            seedRoles(allPermissions);
            seedSuperAdmin();
            log.info("Data seeding completed.");
        } else {
            // Check and add any NEW permissions that were added after initial seeding
            ensureNewPermissionsExist();

        }


    }

    private List<Permission> seedPermissions() {
        String[][] initialPermissions = {
            // Module, Permission Name, Description
            {"PATIENT", "PATIENT_VIEW", "View patients"},
            {"PATIENT", "PATIENT_EDIT", "Create, update, or delete patients"},
            {"APPOINTMENT", "APPOINTMENT_VIEW", "View appointments calendar and details"},
            {"APPOINTMENT", "APPOINTMENT_EDIT", "Create, update, or cancel appointments"},
            {"CLINICAL", "CLINICAL_VIEW", "View clinical charts, notes, and treatment plans"},
            {"CLINICAL", "CLINICAL_EDIT", "Create or edit clinical data"},
            {"BILLING", "BILLING_VIEW", "View invoices and payments"},
            {"BILLING", "BILLING_EDIT", "Issue invoices and record payments"},
            {"INVENTORY", "INVENTORY_VIEW", "View inventory items and stock levels"},
            {"INVENTORY", "INVENTORY_EDIT", "Manage inventory items and stock adjustments"},
            {"REPORT", "REPORT_VIEW", "Generate and view system reports"},
            {"USER", "USER_VIEW", "View staff users and roles"},
            {"USER", "USER_EDIT", "Manage staff users and roles"},
            // Scheduling permissions
            {"SCHEDULING", "SCHEDULE_VIEW", "View dentist availability and shifts"},
            {"SCHEDULING", "SCHEDULE_EDIT", "Manage availability, shifts, and time-off"},
            // Queue management permissions
            {"QUEUE", "QUEUE_VIEW", "View waiting room queue"},
            {"QUEUE", "QUEUE_EDIT", "Check-in patients and manage queue"},
            // Treatment history permission
            {"CLINICAL", "TREATMENT_HISTORY_VIEW", "View completed procedures summary"},
            // Visit summary permissions
            {"VISIT", "VISIT_SUMMARY_VIEW", "View after-visit summaries"},
            {"VISIT", "VISIT_SUMMARY_EDIT", "Generate and edit visit summaries"},
            // Document management permissions
            {"DOCUMENT", "DOCUMENT_VIEW", "View documents and versions"},
            {"DOCUMENT", "DOCUMENT_EDIT", "Upload, categorize, and sign documents"},
            {"DOCUMENT", "DOCUMENT_DELETE", "Delete documents"},
            // Resource and Event permissions
            {"RESOURCE", "RESOURCE_VIEW", "View clinic resources"},
            {"RESOURCE", "RESOURCE_EDIT", "Manage clinic resources"},
            {"SYSTEM_EVENT", "SYSTEM_EVENT_VIEW", "View system events"},
            {"SYSTEM_EVENT", "SYSTEM_EVENT_EDIT", "Manage system events"}
        };

        for (String[] permData : initialPermissions) {
            String module = permData[0];
            String name = permData[1];
            String desc = permData[2];

            if (!permissionRepository.existsByName(name)) {
                Permission perm = Permission.builder()
                        .name(name)
                        .module(module)
                        .description(desc)
                        .build();
                permissionRepository.save(perm);
            }
        }
        return permissionRepository.findAll();
    }

    private void ensureNewPermissionsExist() {
        // Check for and add any missing permissions (added after initial seeding)
        String[][] allPermissions = {
            {"PATIENT", "PATIENT_VIEW", "View patients"},
            {"PATIENT", "PATIENT_EDIT", "Create, update, or delete patients"},
            {"APPOINTMENT", "APPOINTMENT_VIEW", "View appointments calendar and details"},
            {"APPOINTMENT", "APPOINTMENT_EDIT", "Create, update, or cancel appointments"},
            {"CLINICAL", "CLINICAL_VIEW", "View clinical charts, notes, and treatment plans"},
            {"CLINICAL", "CLINICAL_EDIT", "Create or edit clinical data"},
            {"BILLING", "BILLING_VIEW", "View invoices and payments"},
            {"BILLING", "BILLING_EDIT", "Issue invoices and record payments"},
            {"INVENTORY", "INVENTORY_VIEW", "View inventory items and stock levels"},
            {"INVENTORY", "INVENTORY_EDIT", "Manage inventory items and stock adjustments"},
            {"REPORT", "REPORT_VIEW", "Generate and view system reports"},
            {"USER", "USER_VIEW", "View staff users and roles"},
            {"USER", "USER_EDIT", "Manage staff users and roles"},
            {"SCHEDULING", "SCHEDULE_VIEW", "View dentist availability and shifts"},
            {"SCHEDULING", "SCHEDULE_EDIT", "Manage availability, shifts, and time-off"},
            {"QUEUE", "QUEUE_VIEW", "View waiting room queue"},
            {"QUEUE", "QUEUE_EDIT", "Check-in patients and manage queue"},
            {"CLINICAL", "TREATMENT_HISTORY_VIEW", "View completed procedures summary"},
            {"VISIT", "VISIT_SUMMARY_VIEW", "View after-visit summaries"},
            {"VISIT", "VISIT_SUMMARY_EDIT", "Generate and edit visit summaries"},
            {"DOCUMENT", "DOCUMENT_VIEW", "View documents and versions"},
            {"DOCUMENT", "DOCUMENT_EDIT", "Upload, categorize, and sign documents"},
            {"DOCUMENT", "DOCUMENT_DELETE", "Delete documents"},
            {"RESOURCE", "RESOURCE_VIEW", "View clinic resources"},
            {"RESOURCE", "RESOURCE_EDIT", "Manage clinic resources"},
            {"SYSTEM_EVENT", "SYSTEM_EVENT_VIEW", "View system events"},
            {"SYSTEM_EVENT", "SYSTEM_EVENT_EDIT", "Manage system events"},
            {"INVENTORY", "INVENTORY_VIEW", "View inventory and stock levels"},
            {"INVENTORY", "INVENTORY_EDIT", "Manage inventory items and adjustments"}
        };

        boolean hasNewPermissions = false;

        for (String[] permData : allPermissions) {
            if (!permissionRepository.existsByName(permData[1])) {
                Permission perm = Permission.builder()
                        .name(permData[1])
                        .module(permData[0])
                        .description(permData[2])
                        .build();
                permissionRepository.save(perm);
                hasNewPermissions = true;
                log.info("Added missing permission: {}", permData[1]);
            }
        }

        // Always ensure that default roles have their prescribed permissions 
        // (This fixes the issue where Receptionists couldn't see the new modules because their role wasn't updated)
        updateDefaultRolePermissions();
    }

    private void updateDefaultRolePermissions() {
        List<Permission> allPermissions = permissionRepository.findAll();
        
        Role superAdmin = roleRepository.findByName("SUPER_ADMIN").orElse(null);
        if (superAdmin != null) {
            superAdmin.setPermissions(new HashSet<>(allPermissions));
            roleRepository.save(superAdmin);
        }

        Role clinicAdmin = roleRepository.findByName("CLINIC_ADMIN").orElse(null);
        if (clinicAdmin != null) {
            Set<Permission> clinicAdminPerms = allPermissions.stream()
                    .filter(p -> !p.getName().equals("USER_EDIT") && !p.getName().equals("DOCUMENT_DELETE"))
                    .collect(Collectors.toSet());
            clinicAdmin.setPermissions(clinicAdminPerms);
            roleRepository.save(clinicAdmin);
        }

        Role receptionist = roleRepository.findByName("RECEPTIONIST").orElse(null);
        if (receptionist != null) {
            Set<String> receptionistPermNames = Set.of(
                "PATIENT_VIEW", "PATIENT_EDIT",
                "APPOINTMENT_VIEW", "APPOINTMENT_EDIT",
                "BILLING_VIEW", "BILLING_EDIT",
                "SCHEDULE_VIEW",
                "QUEUE_VIEW", "QUEUE_EDIT",
                "TREATMENT_HISTORY_VIEW",
                "VISIT_SUMMARY_VIEW", "VISIT_SUMMARY_EDIT",
                "DOCUMENT_VIEW",
                "INVENTORY_VIEW",
                "RESOURCE_VIEW", "SYSTEM_EVENT_VIEW"
            );
            Set<Permission> receptionistPerms = allPermissions.stream()
                    .filter(p -> receptionistPermNames.contains(p.getName()))
                    .collect(Collectors.toSet());
            receptionist.setPermissions(receptionistPerms);
            roleRepository.save(receptionist);
        }

        Role dentist = roleRepository.findByName("DENTIST").orElse(null);
        if (dentist != null) {
            log.info("Synchronizing permissions for DENTIST role...");
            Set<String> dentistPermNames = Set.of(
                "PATIENT_VIEW", "PATIENT_EDIT",
                "APPOINTMENT_VIEW",
                "CLINICAL_VIEW", "CLINICAL_EDIT",
                "BILLING_VIEW", "BILLING_EDIT",
                "SCHEDULE_VIEW", "SCHEDULE_EDIT",
                "QUEUE_VIEW", "QUEUE_EDIT",
                "TREATMENT_HISTORY_VIEW",
                "VISIT_SUMMARY_VIEW", "VISIT_SUMMARY_EDIT",
                "DOCUMENT_VIEW", "DOCUMENT_EDIT",
                "INVENTORY_VIEW", "INVENTORY_EDIT",
                "RESOURCE_VIEW", "SYSTEM_EVENT_VIEW"
            );
            Set<Permission> dentistPerms = allPermissions.stream()
                    .filter(p -> dentistPermNames.contains(p.getName()))
                    .collect(Collectors.toSet());
            
            // Clear and re-add to ensure a clean state
            dentist.getPermissions().clear();
            dentist.getPermissions().addAll(dentistPerms);
            roleRepository.save(dentist);
            log.info("DENTIST role synchronized with {} permissions", dentist.getPermissions().size());
        }

        //DENTAL_ASSISTANT role 
        Role dentalAssistant = roleRepository.findByName("DENTAL_ASSISTANT").orElse(null);
        if (dentalAssistant != null) {
            log.info("Synchronizing permissions for DENTAL_ASSISTANT role...");
            Set<String> daPermNames = Set.of(
                "PATIENT_VIEW",
                "APPOINTMENT_VIEW",
                "CLINICAL_VIEW",
                "SCHEDULE_VIEW",
                "QUEUE_VIEW", "QUEUE_EDIT",
                "INVENTORY_VIEW", "INVENTORY_EDIT",
                "DOCUMENT_VIEW", "DOCUMENT_EDIT",
                "VISIT_SUMMARY_VIEW",
                "TREATMENT_HISTORY_VIEW",
                "RESOURCE_VIEW", "SYSTEM_EVENT_VIEW"
            );
            Set<Permission> daPerms = allPermissions.stream()
                    .filter(p -> daPermNames.contains(p.getName()))
                    .collect(Collectors.toSet());
            dentalAssistant.getPermissions().clear();
            dentalAssistant.getPermissions().addAll(daPerms);
            roleRepository.save(dentalAssistant);
            log.info("DENTAL_ASSISTANT role synchronized with {} permissions", dentalAssistant.getPermissions().size());
        }
    }

    private Role seedRoles(List<Permission> allPermissions) {
        if (!roleRepository.existsByName("SUPER_ADMIN")) {
            Role superAdmin = Role.builder()
                    .name("SUPER_ADMIN")
                    .description("Full system access")
                    .permissions(new HashSet<>(allPermissions))
                    .build();
            roleRepository.save(superAdmin);
        }

        if (!roleRepository.existsByName("CLINIC_ADMIN")) {
            // Clinic Admin gets everything except USER_EDIT and DOCUMENT_DELETE
            Set<Permission> clinicAdminPerms = allPermissions.stream()
                    .filter(p -> !p.getName().equals("USER_EDIT") && !p.getName().equals("DOCUMENT_DELETE"))
                    .collect(Collectors.toSet());

            Role clinicAdmin = Role.builder()
                    .name("CLINIC_ADMIN")
                    .description("Clinic Administrator")
                    .permissions(clinicAdminPerms)
                    .build();
            roleRepository.save(clinicAdmin);
        }

        if (!roleRepository.existsByName("RECEPTIONIST")) {
            // Receptionist gets Patient and Appointment edits, billing (view+edit for approval), queue, view-only inventory
            Set<String> receptionistPermNames = Set.of(
                "PATIENT_VIEW", "PATIENT_EDIT",
                "APPOINTMENT_VIEW", "APPOINTMENT_EDIT",
                "BILLING_VIEW", "BILLING_EDIT",
                "SCHEDULE_VIEW",
                "QUEUE_VIEW", "QUEUE_EDIT",
                "TREATMENT_HISTORY_VIEW",
                "VISIT_SUMMARY_VIEW", "VISIT_SUMMARY_EDIT",
                "DOCUMENT_VIEW",
                "INVENTORY_VIEW",
                "RESOURCE_VIEW", "SYSTEM_EVENT_VIEW"
            );
            Set<Permission> receptionistPerms = allPermissions.stream()
                    .filter(p -> receptionistPermNames.contains(p.getName()))
                    .collect(Collectors.toSet());

            Role receptionist = Role.builder()
                    .name("RECEPTIONIST")
                    .description("Front Desk Receptionist")
                    .permissions(receptionistPerms)
                    .build();
            roleRepository.save(receptionist);
        }

        if (!roleRepository.existsByName("DENTIST")) {
            // Dentist gets clinical, scheduling, visit summaries, documents, and view-only for queue
            Set<String> dentistPermNames = Set.of(
                "PATIENT_VIEW", "PATIENT_EDIT",
                "APPOINTMENT_VIEW",
                "CLINICAL_VIEW", "CLINICAL_EDIT",
                "BILLING_VIEW", "BILLING_EDIT",
                "SCHEDULE_VIEW", "SCHEDULE_EDIT",
                "QUEUE_VIEW", "QUEUE_EDIT",
                "TREATMENT_HISTORY_VIEW",
                "VISIT_SUMMARY_VIEW", "VISIT_SUMMARY_EDIT",
                "DOCUMENT_VIEW", "DOCUMENT_EDIT",
                "INVENTORY_VIEW", "INVENTORY_EDIT",
                "RESOURCE_VIEW", "SYSTEM_EVENT_VIEW"
            );
            Set<Permission> dentistPerms = allPermissions.stream()
                    .filter(p -> dentistPermNames.contains(p.getName()))
                    .collect(Collectors.toSet());

            Role dentist = Role.builder()
                    .name("DENTIST")
                    .description("Dentist Provider")
                    .permissions(dentistPerms)
                    .build();
            roleRepository.save(dentist);
        }

        if (!roleRepository.existsByName("DENTAL_ASSISTANT")) {
            // Dental Assistant gets patient view, queue management, inventory, documents, and clinic
            Set<String> daPermNames = Set.of(
                "PATIENT_VIEW",
                "APPOINTMENT_VIEW",
                "CLINICAL_VIEW",
                "SCHEDULE_VIEW",
                "QUEUE_VIEW", "QUEUE_EDIT",
                "INVENTORY_VIEW", "INVENTORY_EDIT",
                "DOCUMENT_VIEW", "DOCUMENT_EDIT",
                "VISIT_SUMMARY_VIEW",
                "TREATMENT_HISTORY_VIEW",
                "RESOURCE_VIEW", "SYSTEM_EVENT_VIEW"
            );
            Set<Permission> daPerms = allPermissions.stream()
                    .filter(p -> daPermNames.contains(p.getName()))
                    .collect(Collectors.toSet());

            Role dentalAssistant = Role.builder()
                    .name("DENTAL_ASSISTANT")
                    .description("Dental Assistant")
                    .permissions(daPerms)
                    .build();
            roleRepository.save(dentalAssistant);
        }

        return roleRepository.findByName("SUPER_ADMIN").orElse(null);
    }

    private void seedSuperAdmin() {
        Role superAdminRole = roleRepository.findByName("SUPER_ADMIN").orElse(null);
        if (superAdminRole != null && !userRepository.existsByUsername("admin")) {
            User superAdmin = User.builder()
                    .username("admin")
                    .password(passwordEncoder.encode("admin123"))
                    .firstName("Super")
                    .lastName("Admin")
                    .email("admin@dentaflow.com")
                    .phone("0240000000")
                    .enabled(true)
                    .roles(Set.of(superAdminRole))
                    .build();
            userRepository.save(superAdmin);
            log.info("Super Admin user seeded.");
        }
        
        // Seed default clinic resources
        if (resourceRepository.count() == 0) {
            Resource chair1 = Resource.builder().name("Dental Chair 1").type(Resource.ResourceType.CHAIR).build();
            Resource chair2 = Resource.builder().name("Dental Chair 2").type(Resource.ResourceType.CHAIR).build();
            Resource room1 = Resource.builder().name("Operating Room 1").type(Resource.ResourceType.ROOM).build();
            Resource xray = Resource.builder().name("X-Ray Machine").type(Resource.ResourceType.MACHINE).build();
            resourceRepository.saveAll(Arrays.asList(chair1, chair2, room1, xray));
            log.info("Default clinic resources seeded.");
        }
    }
}
