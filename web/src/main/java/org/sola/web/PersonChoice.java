package org.sola.web;

import jakarta.faces.context.ExternalContext;
import jakarta.faces.model.SelectItem;
import java.io.Serializable;
import java.util.List;
import org.sola.common.RolesConstants;
import org.sola.services.ejb.address.repository.entities.Address;
import org.sola.services.ejb.application.businesslogic.WorkflowEJBLocal;
import org.sola.services.ejb.party.repository.entities.Party;

/** Choosing a person already in the system, or filling in a new one. Shown by WEB-INF/person.xhtml. */
public class PersonChoice implements Serializable {

    private final boolean searchable;
    private final boolean creatable;
    private String search;
    private List<SelectItem> found;
    private String partyId;
    private boolean organisation;
    private String name;
    private String lastName;
    private String addressee;
    private String phone;
    private String email;
    private String address;

    PersonChoice(ExternalContext external) {
        searchable = external.isUserInRole(RolesConstants.PARTY_SEARCH);
        creatable = external.isUserInRole(RolesConstants.PARTY_SAVE);
    }

    void find(WorkflowEJBLocal workflow) {
        partyId = null;
        found = workflow.searchPeople(search).stream().map(person -> new SelectItem(person.getId(),
                Labels.fullName(person.getName(), person.getLastName()) + (person.getRoles() == null ? "" : " (" + person.getRoles() + ")"))).toList();
    }

    /** The new person, or null if one was chosen or nothing was filled in. */
    Party newPerson() {
        if (partyId != null || name == null) {
            return null;
        }
        Party person = new Party();
        person.setTypeCode(organisation ? Party.TYPE_CODE_NON_NATURAL_PERSON : Party.TYPE_CODE_NATURAL_PERSON);
        person.setName(name);
        person.setLastName(organisation ? null : lastName);
        person.setAddressee(organisation ? addressee : null);
        person.setPhone(phone);
        person.setEmail(email);
        if (address != null) {
            Address created = new Address();
            created.setDescription(address);
            person.setAddress(created);
        }
        return person;
    }

    public boolean isSearchable() {
        return searchable;
    }

    public boolean isCreatable() {
        return creatable;
    }

    public boolean isOrganisation() {
        return organisation;
    }

    public void setOrganisation(boolean organisation) {
        this.organisation = organisation;
    }

    public String getSearch() {
        return search;
    }

    public void setSearch(String search) {
        this.search = search;
    }

    public List<SelectItem> getFound() {
        return found;
    }

    public String getPartyId() {
        return partyId;
    }

    public void setPartyId(String partyId) {
        this.partyId = partyId;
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

    public String getAddressee() {
        return addressee;
    }

    public void setAddressee(String addressee) {
        this.addressee = addressee;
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
