package org.sola.web;

import java.io.Serializable;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import org.sola.services.common.EntityAction;
import org.sola.services.ejb.address.repository.entities.Address;
import org.sola.services.ejb.application.repository.entities.Application;
import org.sola.services.ejb.application.repository.entities.ApplicationProperty;
import org.sola.services.ejb.application.repository.entities.Service;
import org.sola.services.ejb.party.repository.entities.Party;

/**
 * What the user can fill in on the job page. It is copied onto a freshly loaded job when saving, so nothing else about the job can be changed
 * from the browser, and a save that fails leaves nothing half done.
 */
public class JobForm implements Serializable {

    /** A task or property on the page. The id is empty for one that is not saved yet. */
    public static class Line implements Serializable {

        private String id;
        private String task;
        private String firstPart;
        private String lastPart;
        private BigDecimal area;
        private BigDecimal value;

        public boolean isSaved() {
            return id != null;
        }

        public String getTask() {
            return task;
        }

        public void setTask(String task) {
            this.task = task;
        }

        public String getFirstPart() {
            return firstPart;
        }

        public void setFirstPart(String firstPart) {
            this.firstPart = firstPart;
        }

        public String getLastPart() {
            return lastPart;
        }

        public void setLastPart(String lastPart) {
            this.lastPart = lastPart;
        }

        public BigDecimal getArea() {
            return area;
        }

        public void setArea(BigDecimal area) {
            this.area = area;
        }

        public BigDecimal getValue() {
            return value;
        }

        public void setValue(BigDecimal value) {
            this.value = value;
        }
    }

    private String nr;
    private String description;
    private String agentId;
    private boolean contactProtected;
    private String name;
    private String lastName;
    private String gender;
    private String phone;
    private String email;
    private String address;
    private final List<Line> tasks = new ArrayList<>();
    private final List<Line> properties = new ArrayList<>();
    private String versions = "";

    static JobForm of(Application job) {
        JobForm form = new JobForm();
        form.nr = job.getNr();
        form.description = job.getDescription();
        form.agentId = job.getAgentId();
        form.versions = versionsOf(job);
        Party contact = job.getContactPerson();
        form.contactProtected = isContactProtected(job);
        if (contact != null && !form.contactProtected) {
            form.name = contact.getName();
            form.lastName = contact.getLastName();
            form.gender = contact.getGenderCode();
            form.phone = contact.getPhone();
            form.email = contact.getEmail();
            form.address = contact.getAddress() == null ? null : contact.getAddress().getDescription();
        }
        if (job.getServiceList() != null) {
            for (Service service : job.getServiceList()) {
                Line line = new Line();
                line.id = service.getId();
                line.task = service.getRequestTypeCode();
                form.tasks.add(line);
            }
        }
        if (job.getPropertyList() != null) {
            for (ApplicationProperty property : job.getPropertyList()) {
                Line line = new Line();
                line.id = property.getId();
                line.firstPart = property.getNameFirstpart();
                line.lastPart = property.getNameLastpart();
                line.area = property.getArea();
                line.value = property.getTotalValue();
                form.properties.add(line);
            }
        }
        return form;
    }

    /** True if someone else saved the job, its contact or one of its properties since this page was opened. */
    boolean isOutOfDate(Application job) {
        return !versions.equals(versionsOf(job));
    }

    void copyTo(Application job) {
        job.setDescription(description);
        job.setAgentId(agentId);
        if (!isContactProtected(job)) {
            copyContact(job);
        }
        copyTasks(job);
        copyProperties(job);
    }

    private void copyContact(Application job) {
        Party contact = job.getContactPerson();
        if (contact == null) {
            if (name == null && lastName == null && phone == null && email == null && address == null) {
                return;
            }
            contact = new Party();
            contact.setTypeCode(Party.TYPE_CODE_NATURAL_PERSON);
        }
        contact.setName(name);
        contact.setLastName(lastName);
        contact.setGenderCode(gender);
        contact.setPhone(phone);
        contact.setEmail(email);
        if (contact.getAddress() != null) {
            contact.getAddress().setDescription(address);
        } else if (address != null) {
            Address created = new Address();
            created.setDescription(address);
            contact.setAddress(created);
        }
        job.setContactPerson(contact);
    }

    /** Tasks can be added here. Taking one off a saved job is a separate action (cancel), with its own permission. */
    private void copyTasks(Application job) {
        List<Service> services = job.getServiceList() == null ? new ArrayList<>() : job.getServiceList();
        int order = services.stream().mapToInt(Service::getServiceOrder).max().orElse(0);
        for (Line line : tasks) {
            if (!line.isSaved()) {
                Service service = new Service();
                service.setRequestTypeCode(line.task);
                service.setServiceOrder(++order);
                services.add(service);
            }
        }
        job.setServiceList(services);
    }

    private void copyProperties(Application job) {
        List<ApplicationProperty> saved = job.getPropertyList() == null ? new ArrayList<>() : job.getPropertyList();
        for (ApplicationProperty property : saved) {
            if (properties.stream().noneMatch(line -> property.getId().equals(line.id))) {
                property.setEntityAction(EntityAction.DELETE);
            }
        }
        for (Line line : properties) {
            if (!line.isSaved()) {
                ApplicationProperty property = new ApplicationProperty();
                property.setNameFirstpart(line.firstPart);
                property.setNameLastpart(line.lastPart);
                property.setArea(line.area == null ? BigDecimal.ZERO : line.area);
                property.setTotalValue(line.value == null ? BigDecimal.ZERO : line.value);
                saved.add(property);
            }
        }
        job.setPropertyList(saved);
    }

    /** The user is not cleared to see the contact: either some fields are hidden, or the person was not loaded at all. */
    private static boolean isContactProtected(Application job) {
        Party contact = job.getContactPerson();
        return contact == null ? !job.isNew() && job.getContactPersonId() != null : contact.isRedacted();
    }

    private static String versionsOf(Application job) {
        StringBuilder text = new StringBuilder().append(job.getRowVersion());
        Party contact = job.getContactPerson();
        if (contact != null) {
            text.append(" contact ").append(contact.getId()).append(' ').append(contact.getRowVersion());
            if (contact.getAddress() != null) {
                text.append(" address ").append(contact.getAddress().getRowVersion());
            }
        }
        if (job.getPropertyList() != null) {
            job.getPropertyList().stream().map(ApplicationProperty::getId).sorted().forEach(id -> text.append(' ').append(id));
        }
        return text.toString();
    }

    public String getNr() {
        return nr;
    }

    public boolean isContactProtected() {
        return contactProtected;
    }

    public List<Line> getTasks() {
        return tasks;
    }

    public List<Line> getProperties() {
        return properties;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public String getAgentId() {
        return agentId;
    }

    public void setAgentId(String agentId) {
        this.agentId = agentId;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getLastName() {
        return lastName;
    }

    public void setLastName(String lastName) {
        this.lastName = lastName;
    }

    public String getGender() {
        return gender;
    }

    public void setGender(String gender) {
        this.gender = gender;
    }

    public String getPhone() {
        return phone;
    }

    public void setPhone(String phone) {
        this.phone = phone;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getAddress() {
        return address;
    }

    public void setAddress(String address) {
        this.address = address;
    }
}
